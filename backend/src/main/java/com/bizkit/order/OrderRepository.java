package com.bizkit.order;

import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.AddOnChoice;
import com.bizkit.common.model.ItemStatus;
import com.bizkit.common.model.OrderItem;

/**
 * What the order endpoints need from the database beyond the floor
 * repository (which already saves checks and course positions).
 * {@link JdbcOrderRepository} is the real one; the tests use a stand-in.
 *
 * <p>Every method here runs inside the floor's transaction
 * ({@code FloorService.changeFloor}), so an order change and the floor's
 * position updates are saved together or not at all.
 */
public interface OrderRepository {

    /** An employee's display name ("Maya R.") and whether they are a SERVER. */
    record EmployeeInfo(String displayName, boolean isServer) {
    }

    /** @return the employee, or null if no such employee exists */
    EmployeeInfo findEmployee(int employeeId);

    /**
     * Inserts a new order item (ID 0) at a position in its course and returns
     * the ID the database gave it. unitPrice is the item's own price; add-ons
     * are saved separately (decision 7, stored prices).
     */
    int insertItem(OrderItem item, int positionInCourse);

    /** Inserts one ORDER_ITEM_ADD_ON row per add-on, each with its own price. */
    void insertAddOns(int orderItemId, ListInterface<AddOnChoice> addOns);

    /**
     * Deletes a held item: its add-on rows, its ITEM_TRANSFER history rows and
     * the item itself, in that order because of the foreign keys.
     */
    void deleteItem(int orderItemId);

    /** Puts a removed item back with its original ID (Undo of a removal). Add-ons go in with insertAddOns. */
    void reinsertItem(OrderItem item, int positionInCourse);

    /** Saves an item's kitchen status (Send: HELD to SENT). */
    void updateItemStatus(int orderItemId, ItemStatus status);
}
