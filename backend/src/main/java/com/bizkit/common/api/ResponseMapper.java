package com.bizkit.common.api;

import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.api.ApiShapes.AddOnChoiceResponse;
import com.bizkit.common.api.ApiShapes.CheckResponse;
import com.bizkit.common.api.ApiShapes.CourseResponse;
import com.bizkit.common.api.ApiShapes.OrderItemResponse;
import com.bizkit.common.api.ApiShapes.UndoState;
import com.bizkit.common.model.AddOnChoice;
import com.bizkit.common.model.Check;
import com.bizkit.common.model.Course;
import com.bizkit.common.model.OrderItem;
import com.bizkit.undo.UndoManagerInterface;

/**
 * Turns model objects into the shared response shapes. This is where the
 * API's derived values come from: an item's unitPriceCents (item plus
 * add-ons), line totals, and a check's total, paid and balance.
 */
public final class ResponseMapper {

    private ResponseMapper() {
    }

    /**
     * @param checkLabel  "Check 1" etc., from the check's position on its table
     *                    (use the label it had before it left the table, for a
     *                    check that was just paid)
     * @param tableNumber the number on the check's table tile
     */
    public static CheckResponse toCheck(Check check, String checkLabel, int tableNumber) {
        ListInterface<Course> courses = check.getCourses();
        CourseResponse[] courseResponses = new CourseResponse[courses.size()];
        int i = 0;
        for (Course course : courses) {
            courseResponses[i++] = toCourse(course);
        }
        return new CheckResponse(
                check.getCheckId(),
                check.getTableId(),
                tableNumber,
                checkLabel,
                check.getServerName(),
                check.getGuestCount(),
                check.getStatus().name(),
                courseResponses,
                check.getTotalCents(),
                check.getPaidCents(),
                check.getBalanceCents(),
                check.getOpenedAt());
    }

    public static CourseResponse toCourse(Course course) {
        ListInterface<OrderItem> items = course.getItems();
        OrderItemResponse[] itemResponses = new OrderItemResponse[items.size()];
        int i = 0;
        for (OrderItem item : items) {
            itemResponses[i++] = toItem(item);
        }
        return new CourseResponse(course.getCourseId(), course.getCourseNumber(), course.getCourseName(), itemResponses);
    }

    public static OrderItemResponse toItem(OrderItem item) {
        ListInterface<AddOnChoice> addOns = item.getAddOns();
        AddOnChoiceResponse[] addOnResponses = new AddOnChoiceResponse[addOns.size()];
        int i = 0;
        for (AddOnChoice addOn : addOns) {
            addOnResponses[i++] = new AddOnChoiceResponse(addOn.getAddOnId(), addOn.getName(), addOn.getPriceCents());
        }
        return new OrderItemResponse(
                item.getOrderItemId(),
                item.getMenuItemId(),
                item.getName(),
                item.getQuantity(),
                addOnResponses,
                item.getUnitPriceWithAddOnsCents(),
                item.getLineTotalCents(),
                item.getStatus().name(),
                item.getSpecialRequest(),
                item.getMovedFrom());
    }

    /**
     * The Undo button as the stack stands now. This version reports canUndo
     * and the label only; the blocked check (a payment, or an item that has
     * moved since) belongs to the undo endpoints in #16, which can replace it.
     */
    public static UndoState undoState(UndoManagerInterface undoManager) {
        boolean canUndo = undoManager.canUndo();
        return new UndoState(canUndo, canUndo ? undoManager.peekLabel() : null, false, null);
    }
}
