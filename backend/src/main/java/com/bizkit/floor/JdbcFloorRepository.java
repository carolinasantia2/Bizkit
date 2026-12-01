package com.bizkit.floor;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.AddOnChoice;
import com.bizkit.common.model.CardPayment;
import com.bizkit.common.model.CashPayment;
import com.bizkit.common.model.Check;
import com.bizkit.common.model.CheckStatus;
import com.bizkit.common.model.Course;
import com.bizkit.common.model.DiningTable;
import com.bizkit.common.model.ItemStatus;
import com.bizkit.common.model.OrderItem;
import com.bizkit.common.model.Payment;
import com.bizkit.common.model.PaymentType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;

/**
 * Loads the floor into our List ADTs and saves changes, with plain JDBC.
 *
 * <p>No query uses ORDER BY: rows come back in any order, and this class
 * puts them in order itself as it inserts them into the Lists (tables by
 * number, checks by ID, items by positionInCourse).
 */
@Repository
public class JdbcFloorRepository implements FloorRepository {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    public JdbcFloorRepository(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Override
    public <T> T inTransaction(Work<T> work) {
        return transactions.execute(status -> work.run());
    }

    // ---------- loading ----------

    @Override
    public ListInterface<Course> loadCourses() {
        ListInterface<Course> courses = new ArrayBasedList<>();
        jdbc.query("SELECT courseId, courseNumber, courseName FROM dbo.COURSE", rs -> {
            Course course = new Course(rs.getInt("courseId"), rs.getInt("courseNumber"), rs.getString("courseName"));
            int position = 0;
            while (position < courses.size() && courses.get(position).getCourseNumber() < course.getCourseNumber()) {
                position++;
            }
            courses.add(position, course);
        });
        return courses;
    }

    @Override
    public ListInterface<DiningTable> loadFloor(ListInterface<Course> courses) {
        ListInterface<DiningTable> tables = loadTables();
        ListInterface<Check> checks = loadOpenChecks(courses);
        ListInterface<AddOnRow> addOns = loadAddOns();
        loadItems(checks, addOns);
        loadPayments(checks);
        loadMovedFromTags(checks, tables);

        // Checks are in ID order, which is the order they were opened, so
        // adding them in that order gives each table its Check 1, Check 2...
        for (Check check : checks) {
            findTable(tables, check.getTableId()).addCheck(check);
        }
        return tables;
    }

    private ListInterface<DiningTable> loadTables() {
        ListInterface<DiningTable> tables = new ArrayBasedList<>();
        jdbc.query("""
                SELECT t.tableId, t.tableNumber, t.seatCapacity, a.areaName
                FROM dbo.DINING_TABLE AS t
                JOIN dbo.SERVICE_AREA AS a ON a.areaId = t.areaId
                """, rs -> {
            DiningTable table = new DiningTable(rs.getInt("tableId"), rs.getInt("tableNumber"),
                    rs.getString("areaName"), rs.getInt("seatCapacity"));
            int position = 0;
            while (position < tables.size() && tables.get(position).getTableNumber() < table.getTableNumber()) {
                position++;
            }
            tables.add(position, table);
        });
        return tables;
    }

    private ListInterface<Check> loadOpenChecks(ListInterface<Course> courses) {
        ListInterface<Check> checks = new ArrayBasedList<>();
        jdbc.query("""
                SELECT c.checkId, c.tableId, c.serverId, c.openedShiftId, c.guestCount, c.openedAt,
                       e.firstName, e.lastName
                FROM dbo.GUEST_CHECK AS c
                JOIN dbo.EMPLOYEE AS e ON e.employeeId = c.serverId
                WHERE c.checkStatus = 'O'
                """, rs -> {
            String serverName = rs.getString("firstName") + " " + rs.getString("lastName").charAt(0) + ".";
            Check check = new Check(rs.getInt("checkId"), rs.getInt("tableId"), rs.getInt("serverId"), serverName,
                    rs.getInt("openedShiftId"), rs.getInt("guestCount"), CheckStatus.OPEN,
                    toLocalDateTime(rs.getTimestamp("openedAt")), null);
            for (Course course : courses) {
                check.addCourse(new Course(course.getCourseId(), course.getCourseNumber(), course.getCourseName()));
            }
            int position = 0;
            while (position < checks.size() && checks.get(position).getCheckId() < check.getCheckId()) {
                position++;
            }
            checks.add(position, check);
        });
        return checks;
    }

    /** One add-on row, held until its order item is built. */
    private record AddOnRow(int orderItemId, AddOnChoice choice) {
    }

    private ListInterface<AddOnRow> loadAddOns() {
        ListInterface<AddOnRow> rows = new ArrayBasedList<>();
        jdbc.query("""
                SELECT oia.orderItemId, oia.addOnId, oia.addOnPrice, me.entryName
                FROM dbo.ORDER_ITEM_ADD_ON AS oia
                JOIN dbo.ORDER_ITEM AS oi ON oi.orderItemId = oia.orderItemId
                JOIN dbo.GUEST_CHECK AS c ON c.checkId = oi.checkId
                JOIN dbo.MENU_ENTRY AS me ON me.entryId = oia.addOnId
                WHERE c.checkStatus = 'O'
                """, rs -> {
            rows.add(new AddOnRow(rs.getInt("orderItemId"),
                    new AddOnChoice(rs.getInt("addOnId"), rs.getString("entryName"), toCents(rs.getBigDecimal("addOnPrice")))));
        });
        return rows;
    }

    /** One order item row, held with its position until it's placed in its course. */
    private record ItemRow(OrderItem item, int position) {
    }

    private void loadItems(ListInterface<Check> checks, ListInterface<AddOnRow> addOns) {
        ListInterface<ItemRow> rows = new ArrayBasedList<>();
        jdbc.query("""
                SELECT oi.orderItemId, oi.checkId, oi.menuItemId, oi.courseId, oi.quantity, oi.unitPrice,
                       oi.positionInCourse, oi.itemStatus, oi.specialRequest, oi.addedAt, me.entryName
                FROM dbo.ORDER_ITEM AS oi
                JOIN dbo.GUEST_CHECK AS c ON c.checkId = oi.checkId
                JOIN dbo.MENU_ENTRY AS me ON me.entryId = oi.menuItemId
                WHERE c.checkStatus = 'O'
                """, rs -> {
            int orderItemId = rs.getInt("orderItemId");
            ListInterface<AddOnChoice> itemAddOns = new ArrayBasedList<>();
            for (AddOnRow addOn : addOns) {
                if (addOn.orderItemId() == orderItemId) {
                    itemAddOns.add(addOn.choice());
                }
            }
            OrderItem item = new OrderItem(orderItemId, rs.getInt("checkId"), rs.getInt("menuItemId"),
                    rs.getString("entryName"), rs.getInt("courseId"), rs.getInt("quantity"),
                    toCents(rs.getBigDecimal("unitPrice")), itemAddOns,
                    ItemStatus.fromDbCode(rs.getString("itemStatus").charAt(0)),
                    rs.getString("specialRequest"), toLocalDateTime(rs.getTimestamp("addedAt")));
            rows.add(new ItemRow(item, rs.getInt("positionInCourse")));
        });

        // Place items lowest position first, so each lands at its saved position.
        boolean[] placed = new boolean[rows.size()];
        for (int round = 0; round < rows.size(); round++) {
            int next = -1;
            for (int i = 0; i < rows.size(); i++) {
                if (!placed[i] && (next == -1 || rows.get(i).position() < rows.get(next).position())) {
                    next = i;
                }
            }
            placed[next] = true;
            OrderItem item = rows.get(next).item();
            Check check = findCheck(checks, item.getCheckId());
            check.getCourse(item.getCourseId()).addItem(item);
        }
    }

    private void loadPayments(ListInterface<Check> checks) {
        jdbc.query("""
                SELECT p.paymentId, p.checkId, p.shiftId, p.processedByEmployeeId, p.amount, p.tipAmount,
                       p.paymentType, p.paidAt, cp.cardLastFour, cp.authCode, sp.amountTendered
                FROM dbo.PAYMENT AS p
                JOIN dbo.GUEST_CHECK AS c ON c.checkId = p.checkId
                LEFT JOIN dbo.CARD_PAYMENT AS cp ON cp.paymentId = p.paymentId
                LEFT JOIN dbo.CASH_PAYMENT AS sp ON sp.paymentId = p.paymentId
                WHERE c.checkStatus = 'O'
                """, rs -> {
            findCheck(checks, rs.getInt("checkId")).addPayment(toPayment(rs));
        });
    }

    private static Payment toPayment(ResultSet rs) throws SQLException {
        int id = rs.getInt("paymentId");
        int checkId = rs.getInt("checkId");
        int shiftId = rs.getInt("shiftId");
        int by = rs.getInt("processedByEmployeeId");
        int amount = toCents(rs.getBigDecimal("amount"));
        int tip = toCents(rs.getBigDecimal("tipAmount"));
        LocalDateTime paidAt = toLocalDateTime(rs.getTimestamp("paidAt"));
        return switch (PaymentType.fromDbCode(rs.getString("paymentType").charAt(0))) {
            case CARD -> new CardPayment(id, checkId, shiftId, by, amount, tip, paidAt,
                    rs.getString("cardLastFour"), rs.getString("authCode"));
            case CASH -> new CashPayment(id, checkId, shiftId, by, amount, tip, paidAt,
                    toCents(rs.getBigDecimal("amountTendered")));
            case OTHER -> new Payment(id, checkId, shiftId, by, amount, tip, paidAt);
        };
    }

    /**
     * Rebuilds the "Merged from Table 2" style tags after a restart, from each
     * item's most recent ITEM_TRANSFER that changed its check. While the app
     * runs, the floor service keeps the tags itself. A move to another table
     * says "Merged" if the target check already existed and "Moved" if the move
     * created it; a move within one table was a split.
     */
    private void loadMovedFromTags(ListInterface<Check> checks, ListInterface<DiningTable> tables) {
        jdbc.query("""
                SELECT it.orderItemId, it.fromCheckId, it.transferredAt,
                       fc.tableId AS fromTableId, tc.tableId AS toTableId, tc.openedAt AS toOpenedAt
                FROM dbo.ITEM_TRANSFER AS it
                JOIN dbo.GUEST_CHECK AS fc ON fc.checkId = it.fromCheckId
                JOIN dbo.GUEST_CHECK AS tc ON tc.checkId = it.toCheckId
                WHERE it.transferId = (
                    SELECT MAX(latest.transferId)
                    FROM dbo.ITEM_TRANSFER AS latest
                    WHERE latest.orderItemId = it.orderItemId AND latest.fromCheckId <> latest.toCheckId
                )
                """, rs -> {
            OrderItem item = null;
            for (Check check : checks) {
                item = check.findItem(rs.getInt("orderItemId"));
                if (item != null) {
                    break;
                }
            }
            if (item == null) {
                return;
            }
            int fromTableId = rs.getInt("fromTableId");
            boolean createdByMove = !toLocalDateTime(rs.getTimestamp("toOpenedAt"))
                    .isBefore(toLocalDateTime(rs.getTimestamp("transferredAt")));
            if (fromTableId == rs.getInt("toTableId")) {
                item.setMovedFrom("Split from Check " + labelNumber(checks, fromTableId, rs.getInt("fromCheckId")));
            } else {
                int fromTableNumber = findTable(tables, fromTableId).getTableNumber();
                item.setMovedFrom((createdByMove ? "Moved from Table " : "Merged from Table ") + fromTableNumber);
            }
        });
    }

    /** The label number a check has among its table's open checks (1 if it's no longer open). */
    private static int labelNumber(ListInterface<Check> checks, int tableId, int checkId) {
        int number = 0;
        for (Check check : checks) {
            if (check.getTableId() == tableId) {
                number++;
                if (check.getCheckId() == checkId) {
                    return number;
                }
            }
        }
        return 1;
    }

    // ---------- reading and saving ----------

    @Override
    public int currentShiftId() {
        Integer shiftId = jdbc.queryForObject("SELECT MAX(shiftId) FROM dbo.SHIFT WHERE closedAt IS NULL", Integer.class);
        if (shiftId == null) {
            throw new IllegalStateException("There is no open shift.");
        }
        return shiftId;
    }

    @Override
    public CheckStatus findCheckStatus(int checkId) {
        String code = jdbc.query("SELECT checkStatus FROM dbo.GUEST_CHECK WHERE checkId = ?",
                rs -> rs.next() ? rs.getString(1) : null, checkId);
        return code == null ? null : CheckStatus.fromDbCode(code.charAt(0));
    }

    @Override
    public int findItemCheckId(int orderItemId) {
        Integer checkId = jdbc.query("SELECT checkId FROM dbo.ORDER_ITEM WHERE orderItemId = ?",
                rs -> rs.next() ? rs.getInt(1) : null, orderItemId);
        return checkId == null ? 0 : checkId;
    }

    @Override
    public int insertCheck(Check check) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO dbo.GUEST_CHECK (tableId, serverId, openedShiftId, guestCount, checkStatus, openedAt, closedAt)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, check.getTableId());
            ps.setInt(2, check.getServerId());
            ps.setInt(3, check.getOpenedShiftId());
            ps.setInt(4, check.getGuestCount());
            ps.setString(5, String.valueOf(check.getStatus().getDbCode()));
            ps.setTimestamp(6, Timestamp.valueOf(check.getOpenedAt()));
            ps.setTimestamp(7, check.getClosedAt() == null ? null : Timestamp.valueOf(check.getClosedAt()));
            return ps;
        }, keys);
        return keys.getKey().intValue();
    }

    @Override
    public void updateCheckStatus(Check check) {
        jdbc.update("UPDATE dbo.GUEST_CHECK SET checkStatus = ?, closedAt = ? WHERE checkId = ?",
                String.valueOf(check.getStatus().getDbCode()),
                check.getClosedAt() == null ? null : Timestamp.valueOf(check.getClosedAt()),
                check.getCheckId());
    }

    @Override
    public void saveCourse(Check check, Course course) {
        int position = 0;
        for (OrderItem item : course.getItems()) {
            jdbc.update("UPDATE dbo.ORDER_ITEM SET checkId = ?, courseId = ?, positionInCourse = ? WHERE orderItemId = ?",
                    check.getCheckId(), course.getCourseId(), position, item.getOrderItemId());
            position++;
        }
    }

    @Override
    public void insertTransfer(int orderItemId, int fromCheckId, int toCheckId, int fromCourseId, int toCourseId,
                               int employeeId, LocalDateTime transferredAt) {
        jdbc.update("""
                INSERT INTO dbo.ITEM_TRANSFER (orderItemId, fromCheckId, toCheckId, fromCourseId, toCourseId, employeeId, transferredAt)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, orderItemId, fromCheckId, toCheckId, fromCourseId, toCourseId, employeeId,
                Timestamp.valueOf(transferredAt));
    }

    @Override
    public int insertPayment(Payment payment) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO dbo.PAYMENT (checkId, shiftId, processedByEmployeeId, amount, tipAmount, paymentType, paidAt)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, payment.getCheckId());
            ps.setInt(2, payment.getShiftId());
            ps.setInt(3, payment.getProcessedByEmployeeId());
            ps.setBigDecimal(4, toDecimal(payment.getAmountCents()));
            ps.setBigDecimal(5, toDecimal(payment.getTipCents()));
            ps.setString(6, String.valueOf(payment.getPaymentType().getDbCode()));
            ps.setTimestamp(7, Timestamp.valueOf(payment.getPaidAt()));
            return ps;
        }, keys);
        int paymentId = keys.getKey().intValue();
        if (payment instanceof CardPayment card) {
            jdbc.update("INSERT INTO dbo.CARD_PAYMENT (paymentId, cardLastFour, authCode) VALUES (?, ?, ?)",
                    paymentId, card.getCardLastFour(), card.getAuthCode());
        } else if (payment instanceof CashPayment cash) {
            jdbc.update("INSERT INTO dbo.CASH_PAYMENT (paymentId, amountTendered) VALUES (?, ?)",
                    paymentId, toDecimal(cash.getAmountTenderedCents()));
        }
        return paymentId;
    }

    // ---------- helpers ----------

    private static DiningTable findTable(ListInterface<DiningTable> tables, int tableId) {
        for (DiningTable table : tables) {
            if (table.getTableId() == tableId) {
                return table;
            }
        }
        throw new IllegalStateException("Table " + tableId + " is in the data but not in DINING_TABLE.");
    }

    private static Check findCheck(ListInterface<Check> checks, int checkId) {
        for (Check check : checks) {
            if (check.getCheckId() == checkId) {
                return check;
            }
        }
        throw new IllegalStateException("Check " + checkId + " isn't an open check.");
    }

    /** DECIMAL(8,2) dollars to integer cents, e.g. 13.50 to 1350. */
    static int toCents(BigDecimal amount) {
        return amount.movePointRight(2).intValueExact();
    }

    /** Integer cents to DECIMAL(8,2) dollars, e.g. 1350 to 13.50. */
    static BigDecimal toDecimal(int cents) {
        return BigDecimal.valueOf(cents, 2);
    }

    private static LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
