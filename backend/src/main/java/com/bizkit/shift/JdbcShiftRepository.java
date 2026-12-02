package com.bizkit.shift;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.Shift;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;

// Loads and writes shift data with plain JDBC. No ORDER BY or GROUP BY: all aggregation and
// sorting happens in ShiftService. Same style as JdbcFloorRepository.
@Repository
public class JdbcShiftRepository implements ShiftRepository {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    public JdbcShiftRepository(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Override
    public <T> T inTransaction(Work<T> work) {
        return transactions.execute(status -> work.run());
    }

    @Override
    public Shift findShift(int shiftId) {
        return jdbc.query("""
                SELECT shiftId, shiftName, businessDate, openedAt, closedAt, closedByEmployeeId
                FROM dbo.SHIFT
                WHERE shiftId = ?
                """, rs -> {
            if (!rs.next()) {
                return null;
            }
            LocalDateTime closedAt = toLocalDateTime(rs.getTimestamp("closedAt"));
            Integer closedBy = rs.getObject("closedByEmployeeId", Integer.class);
            return new Shift(
                    rs.getInt("shiftId"),
                    rs.getString("shiftName"),
                    toLocalDate(rs.getDate("businessDate")),
                    toLocalDateTime(rs.getTimestamp("openedAt")),
                    closedAt,
                    closedBy);
        }, shiftId);
    }

    // Returns one row per (order item, add-on) pair. Items with no add-ons appear
    // once with addOnPrice NULL (mapped to 0). "Became PAID in this shift" means
    // the check has at least one PAYMENT row with shiftId = ?.
    @Override
    public ListInterface<SoldLine> soldLinesForShift(int shiftId) {
        ListInterface<SoldLine> rows = new ArrayBasedList<>();
        jdbc.query("""
                SELECT gc.checkId, oi.orderItemId, oi.menuItemId, me.entryName AS name,
                       oi.quantity, oi.unitPrice, oia.addOnPrice
                FROM dbo.GUEST_CHECK gc
                JOIN dbo.ORDER_ITEM oi ON oi.checkId = gc.checkId
                JOIN dbo.MENU_ENTRY me ON me.entryId = oi.menuItemId
                LEFT JOIN dbo.ORDER_ITEM_ADD_ON oia ON oia.orderItemId = oi.orderItemId
                WHERE gc.checkStatus = 'P'
                  AND EXISTS (
                      SELECT 1 FROM dbo.PAYMENT p
                      WHERE p.checkId = gc.checkId AND p.shiftId = ?
                  )
                """, rs -> {
            BigDecimal addOnRaw = rs.getBigDecimal("addOnPrice");
            rows.add(new SoldLine(
                    rs.getInt("checkId"),
                    rs.getInt("orderItemId"),
                    rs.getInt("menuItemId"),
                    rs.getString("name"),
                    rs.getInt("quantity"),
                    toCents(rs.getBigDecimal("unitPrice")),
                    addOnRaw == null ? 0 : toCents(addOnRaw)));
        }, shiftId);
        return rows;
    }

    @Override
    public Shift findCurrentShift() {
        return jdbc.query("""
                SELECT shiftId, shiftName, businessDate, openedAt, closedAt, closedByEmployeeId
                FROM dbo.SHIFT
                WHERE closedAt IS NULL
                """, rs -> {
            if (!rs.next()) {
                return null;
            }
            return new Shift(
                    rs.getInt("shiftId"),
                    rs.getString("shiftName"),
                    toLocalDate(rs.getDate("businessDate")),
                    toLocalDateTime(rs.getTimestamp("openedAt")),
                    null,
                    null);
        });
    }

    @Override
    public boolean employeeExists(int employeeId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(1) FROM dbo.EMPLOYEE WHERE employeeId = ?", Integer.class, employeeId);
        return count != null && count > 0;
    }

    @Override
    public ListInterface<LocalDateTime> paidAtForShift(int shiftId) {
        ListInterface<LocalDateTime> times = new ArrayBasedList<>();
        jdbc.query("""
                SELECT paidAt FROM dbo.PAYMENT WHERE shiftId = ?
                """, rs -> {
            times.add(toLocalDateTime(rs.getTimestamp("paidAt")));
        }, shiftId);
        return times;
    }

    @Override
    public void insertCarryover(int shiftId, int checkId, int employeeId, LocalDateTime carriedAt) {
        jdbc.update("""
                INSERT INTO dbo.SHIFT_CARRYOVER (shiftId, checkId, confirmedByEmployeeId, carriedAt)
                VALUES (?, ?, ?, ?)
                """, shiftId, checkId, employeeId, Timestamp.valueOf(carriedAt));
    }

    @Override
    public void closeShift(int shiftId, int employeeId, LocalDateTime closedAt) {
        jdbc.update("""
                UPDATE dbo.SHIFT SET closedAt = ?, closedByEmployeeId = ? WHERE shiftId = ?
                """, Timestamp.valueOf(closedAt), employeeId, shiftId);
    }

    @Override
    public int insertShift(String shiftName, LocalDate businessDate, LocalDateTime openedAt) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO dbo.SHIFT (shiftName, businessDate, openedAt)
                    VALUES (?, ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, shiftName);
            ps.setDate(2, Date.valueOf(businessDate));
            ps.setTimestamp(3, Timestamp.valueOf(openedAt));
            return ps;
        }, keys);
        return keys.getKey().intValue();
    }

    // DECIMAL(8,2) dollars → integer cents, e.g. 13.50 → 1350.
    static int toCents(BigDecimal amount) {
        return amount.movePointRight(2).intValueExact();
    }

    private static LocalDateTime toLocalDateTime(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime();
    }

    private static LocalDate toLocalDate(Date d) {
        return d == null ? null : d.toLocalDate();
    }
}
