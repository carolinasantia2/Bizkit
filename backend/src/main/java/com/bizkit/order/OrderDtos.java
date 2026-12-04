package com.bizkit.order;

/**
 * Request bodies for the order endpoints (docs/api.md). Numbers are boxed so
 * a missing field arrives as null and can be reported as 400, instead of
 * silently becoming 0.
 */
public final class OrderDtos {

    private OrderDtos() {
    }

    /** POST /checks */
    public record OpenCheckRequest(Integer tableId, Integer serverId, Integer guestCount) {
    }

    /** POST /checks/{checkId}/items. addOnIds, courseId and specialRequest are optional; quantity defaults to 1. */
    public record AddItemRequest(Integer menuItemId, int[] addOnIds, Integer courseId, Integer quantity,
                                 String specialRequest) {
    }

    /** POST /checks/{checkId}/send. courseIds null or omitted sends every held item. */
    public record SendRequest(int[] courseIds) {
    }
}
