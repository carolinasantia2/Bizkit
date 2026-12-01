package com.bizkit.shift;

import com.bizkit.common.model.CategoryTotal;
import com.bizkit.common.model.ReportRow;

// Response shapes for the shift endpoints. Fields match docs/api.md section 2 exactly.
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
}
