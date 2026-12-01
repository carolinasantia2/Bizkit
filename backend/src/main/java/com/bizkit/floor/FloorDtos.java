package com.bizkit.floor;

import com.bizkit.common.api.ApiShapes.CheckResponse;
import com.bizkit.common.api.ApiShapes.UndoState;

/**
 * Request bodies and floor-only response shapes, exactly as docs/api.md
 * defines them for the six floor endpoints. Number fields in requests are
 * Integer so a missing value can be told apart from 0 and rejected.
 */
public final class FloorDtos {

    private FloorDtos() {
    }

    // ---------- requests ----------

    /** POST /checks/{checkId}/items/move-course */
    public record MoveCourseRequest(int[] orderItemIds, Integer targetCourseId) {
    }

    /** POST /items/move-table. targetCheckId: null, an open check on the target table, or -1 for a new check. */
    public record MoveTableRequest(int[] orderItemIds, Integer targetTableId, Integer targetCheckId) {
    }

    /** POST /checks/{checkId}/split */
    public record SplitRequest(int[] orderItemIds) {
    }

    /** POST /checks/{checkId}/payments */
    public record PaymentRequest(
            String paymentType,
            Integer amountCents,
            Integer tipCents,
            String cardLastFour,
            String authCode,
            Integer amountTenderedCents) {
    }

    // ---------- responses ----------

    /** TableSummary, for GET /tables. */
    public record TableSummary(int tableId, int tableNumber, String areaName, int openCheckCount, int openTotalCents) {
    }

    /** ChangeResult plus result and options, for POST /items/move-table. */
    public record MoveTableResponse(
            String result,
            CheckResponse[] options,
            CheckResponse[] checks,
            int[] removedCheckIds,
            UndoState undo,
            String message) {
    }

    /** The payment part of POST /checks/{checkId}/payments. */
    public record PaymentInfo(
            int paymentId,
            String paymentType,
            int amountCents,
            int tipCents,
            int changeDueCents,
            int remainingCents) {
    }

    /** Shown when a check becomes paid while others on its table are still open. */
    public record PaymentWarning(String code, int openCheckCount, String message) {
    }

    /** ChangeResult plus payment and warning, for POST /checks/{checkId}/payments. */
    public record PaymentResponse(
            PaymentInfo payment,
            PaymentWarning warning,
            CheckResponse[] checks,
            int[] removedCheckIds,
            UndoState undo,
            String message) {
    }
}
