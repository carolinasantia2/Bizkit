package com.bizkit.order;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.AddOnChoice;
import com.bizkit.common.model.ItemStatus;
import com.bizkit.common.model.OrderItem;

/** An in-memory stand-in for the order tables, recording what was saved. */
class FakeOrderRepository implements OrderRepository {

    int nextItemId = 100;
    /** Every inserted item: [orderItemId, unitPriceCents (base, without add-ons), position]. */
    final ListInterface<int[]> inserted = new ArrayBasedList<>();
    int addOnRowsInserted = 0;
    final ListInterface<Integer> deleted = new ArrayBasedList<>();
    final ListInterface<int[]> reinserted = new ArrayBasedList<>();
    final ListInterface<Integer> sent = new ArrayBasedList<>();

    @Override
    public EmployeeInfo findEmployee(int employeeId) {
        return switch (employeeId) {
            case 1 -> new EmployeeInfo("Jordan L.", true);
            case 2 -> new EmployeeInfo("Maya R.", true);
            case 3 -> new EmployeeInfo("Sam C.", true);
            case 4 -> new EmployeeInfo("Alex K.", false); // the host: not a server
            default -> null;
        };
    }

    @Override
    public int insertItem(OrderItem item, int positionInCourse) {
        int id = nextItemId++;
        inserted.add(new int[] { id, item.getUnitPriceCents(), positionInCourse });
        return id;
    }

    @Override
    public void insertAddOns(int orderItemId, ListInterface<AddOnChoice> addOns) {
        addOnRowsInserted += addOns.size();
    }

    @Override
    public void deleteItem(int orderItemId) {
        deleted.add(orderItemId);
    }

    @Override
    public void reinsertItem(OrderItem item, int positionInCourse) {
        reinserted.add(new int[] { item.getOrderItemId(), positionInCourse });
    }

    @Override
    public void updateItemStatus(int orderItemId, ItemStatus status) {
        if (status == ItemStatus.SENT) {
            sent.add(orderItemId);
        }
    }
}
