package com.bizkit.shift;

import com.bizkit.common.api.ApiShapes.CheckResponse;
import com.bizkit.common.api.ApiShapes.UndoState;
import com.bizkit.common.model.CategoryTotal;
import com.bizkit.common.model.ReportRow;

// Response shapes and request bodies for the shift endpoints. Fields match docs/api.md section 2 exactly.
public final class ShiftDtos {

    private ShiftDtos() {
    }

    // GET /shifts/{shiftId}/report
    public record ShiftReportResponse(
            int shiftId,
            String shiftName,
            String status,
            String sortBy,
            String algorithm,
            int paidCheckCount,
            int paidTotalCents,
            ReportRow[] rows,
            CategoryTotal[] categoryTotals) {
    }

    // GET /shifts/current/summary
    public record ShiftSummaryResponse(
            int shiftId,
            String shiftName,
            String status,
            int paidCheckCount,
            int paidTotalCents,
            CheckResponse[] openChecks) {
    }

    // POST /shifts/current/close – request body
    public record ShiftCloseRequest(boolean carryOver, int employeeId, String nextShiftName) {
    }

    // POST /shifts/current/close – success response
    public record ShiftCloseResponse(
            int closedShiftId,
            int nextShiftId,
            int[] carriedOverCheckIds,
            CheckResponse[] checks,
            int[] removedCheckIds,
            UndoState undo,
            String message) {
    }
}
