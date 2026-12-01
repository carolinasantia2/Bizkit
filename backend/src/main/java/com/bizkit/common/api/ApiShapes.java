package com.bizkit.common.api;

import java.time.LocalDateTime;

/**
 * The shared response shapes from docs/api.md section 2. Every screen reuses
 * these, so every endpoint must return exactly these fields. Build them from
 * the model classes with {@link ResponseMapper}, never by hand.
 *
 * <p>Lists in responses are plain arrays, so Jackson writes them as JSON
 * arrays and no java.util collection is involved.
 */
public final class ApiShapes {

    private ApiShapes() {
    }

    /** AddOnChoice: one add-on on an order item. */
    public record AddOnChoiceResponse(int addOnId, String name, int priceCents) {
    }

    /** OrderItem: one line on a check. unitPriceCents includes the add-ons. */
    public record OrderItemResponse(
            int orderItemId,
            int menuItemId,
            String name,
            int quantity,
            AddOnChoiceResponse[] addOns,
            int unitPriceCents,
            int lineTotalCents,
            String status,
            String specialRequest,
            String movedFrom) {
    }

    /** Course (inside a Check): every course is present, even when empty. */
    public record CourseResponse(int courseId, int courseNumber, String courseName, OrderItemResponse[] items) {
    }

    /** Check: one bill, with its courses and money state. */
    public record CheckResponse(
            int checkId,
            int tableId,
            int tableNumber,
            String checkLabel,
            String serverName,
            int guestCount,
            String status,
            CourseResponse[] courses,
            int totalCents,
            int paidCents,
            int balanceCents,
            LocalDateTime openedAt) {
    }

    /** UndoState: the top-bar Undo button. */
    public record UndoState(boolean canUndo, String label, boolean blocked, String blockedReason) {
    }

    /** ChangeResult: returned by every endpoint that changes data. */
    public record ChangeResult(CheckResponse[] checks, int[] removedCheckIds, UndoState undo, String message) {
    }
}
