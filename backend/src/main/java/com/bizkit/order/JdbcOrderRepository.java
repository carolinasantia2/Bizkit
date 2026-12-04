package com.bizkit.order;

import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.AddOnChoice;
import com.bizkit.common.model.ItemStatus;
import com.bizkit.common.model.OrderItem;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;

/**
 * Saves order items with plain JDBC, in the same style as the floor
 * repository. No ORDER BY or GROUP BY.
 */
@Repository
public class JdbcOrderRepository implements OrderRepository {

    private final JdbcTemplate jdbc;

    public JdbcOrderRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public EmployeeInfo findEmployee(int employeeId) {
        return jdbc.query("""
                SELECT e.firstName, e.lastName,
                       CASE WHEN s.employeeId IS NULL THEN 0 ELSE 1 END AS isServer
                FROM dbo.EMPLOYEE AS e
                LEFT JOIN dbo.SERVER AS s ON s.employeeId = e.employeeId
                WHERE e.employeeId = ?
                """, rs -> {
            if (!rs.next()) {
                return null;
            }
            // Same display name as the floor repository, e.g. "Maya R."
            String name = rs.getString("firstName") + " " + rs.getString("lastName").charAt(0) + ".";
            return new EmployeeInfo(name, rs.getInt("isServer") == 1);
        }, employeeId);
    }

    @Override
    public int insertItem(OrderItem item, int positionInCourse) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO dbo.ORDER_ITEM (checkId, menuItemId, courseId, quantity, unitPrice,
                                                positionInCourse, itemStatus, specialRequest, addedAt)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS);
            fillItem(ps, 1, item, positionInCourse);
            return ps;
        }, keys);
        return keys.getKey().intValue();
    }

    @Override
    public void insertAddOns(int orderItemId, ListInterface<AddOnChoice> addOns) {
        for (AddOnChoice addOn : addOns) {
            jdbc.update("INSERT INTO dbo.ORDER_ITEM_ADD_ON (orderItemId, addOnId, addOnPrice) VALUES (?, ?, ?)",
                    orderItemId, addOn.getAddOnId(), toDecimal(addOn.getPriceCents()));
        }
    }

    @Override
    public void deleteItem(int orderItemId) {
        jdbc.update("DELETE FROM dbo.ORDER_ITEM_ADD_ON WHERE orderItemId = ?", orderItemId);
        jdbc.update("DELETE FROM dbo.ITEM_TRANSFER WHERE orderItemId = ?", orderItemId);
        jdbc.update("DELETE FROM dbo.ORDER_ITEM WHERE orderItemId = ?", orderItemId);
    }

    /**
     * Inserts the row with its original ID. IDENTITY_INSERT is per connection,
     * which is why this must run inside the floor's transaction: every
     * statement there uses the same connection.
     */
    @Override
    public void reinsertItem(OrderItem item, int positionInCourse) {
        jdbc.execute("SET IDENTITY_INSERT dbo.ORDER_ITEM ON");
        try {
            jdbc.update(connection -> {
                PreparedStatement ps = connection.prepareStatement("""
                        INSERT INTO dbo.ORDER_ITEM (orderItemId, checkId, menuItemId, courseId, quantity, unitPrice,
                                                    positionInCourse, itemStatus, specialRequest, addedAt)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """);
                ps.setInt(1, item.getOrderItemId());
                fillItem(ps, 2, item, positionInCourse);
                return ps;
            });
        } finally {
            jdbc.execute("SET IDENTITY_INSERT dbo.ORDER_ITEM OFF");
        }
    }

    @Override
    public void updateItemStatus(int orderItemId, ItemStatus status) {
        jdbc.update("UPDATE dbo.ORDER_ITEM SET itemStatus = ? WHERE orderItemId = ?",
                String.valueOf(status.getDbCode()), orderItemId);
    }

    /** Sets the nine item columns, starting at parameter {@code first}. */
    private static void fillItem(PreparedStatement ps, int first, OrderItem item, int positionInCourse)
            throws java.sql.SQLException {
        ps.setInt(first, item.getCheckId());
        ps.setInt(first + 1, item.getMenuItemId());
        ps.setInt(first + 2, item.getCourseId());
        ps.setInt(first + 3, item.getQuantity());
        ps.setBigDecimal(first + 4, toDecimal(item.getUnitPriceCents()));
        ps.setInt(first + 5, positionInCourse);
        ps.setString(first + 6, String.valueOf(item.getStatus().getDbCode()));
        if (item.getSpecialRequest() == null) {
            ps.setNull(first + 7, Types.VARCHAR);
        } else {
            ps.setString(first + 7, item.getSpecialRequest());
        }
        ps.setTimestamp(first + 8, Timestamp.valueOf(item.getAddedAt()));
    }

    /** Integer cents to DECIMAL(8,2) dollars, e.g. 1350 to 13.50. */
    static BigDecimal toDecimal(int cents) {
        return BigDecimal.valueOf(cents, 2);
    }
}
