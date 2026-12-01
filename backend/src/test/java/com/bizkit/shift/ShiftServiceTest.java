package com.bizkit.shift;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.common.error.ApiException;
import com.bizkit.common.error.ErrorCodes;
import com.bizkit.common.model.ReportRow;
import com.bizkit.common.model.SortTiming;
import com.bizkit.shift.ShiftDtos.ShiftReportResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

// Unit tests for ShiftService, run entirely in memory via FakeShiftRepository.
// Fake data: Burger(menuItemId=10, qty=2, rev=3000), Soda(20, qty=3, rev=900),
// Salad(30, qty=1, rev=800). paidCheckCount=2, paidTotalCents=4700.
class ShiftServiceTest {

    private ShiftService service;

    @BeforeEach
    void setUp() {
        service = new ShiftService(
                new FakeShiftRepository(),
                rows -> new ArrayBasedList<>());   // no-op category totals
    }

    // ---------- helpers ----------

    private static ApiException error(int status, String code, Runnable call) {
        ApiException e = assertThrows(ApiException.class, call::run);
        assertEquals(status, e.getStatus().value());
        assertEquals(code, e.getCode());
        return e;
    }

    private static ReportRow rowFor(ShiftReportResponse resp, int menuItemId) {
        for (ReportRow r : resp.rows()) {
            if (r.menuItemId() == menuItemId) {
                return r;
            }
        }
        return null;
    }

    // ======================================================================
    @Nested
    class Report {

        @Test
        void unknownShift_404() {
            error(404, ErrorCodes.SHIFT_NOT_FOUND,
                    () -> service.report(FakeShiftRepository.MISSING_SHIFT_ID, null, null));
        }

        @Test
        void badSortBy_400() {
            error(400, ErrorCodes.VALIDATION_FAILED,
                    () -> service.report(1, "invalid", null));
        }

        @Test
        void badAlgorithm_400() {
            error(400, ErrorCodes.VALIDATION_FAILED,
                    () -> service.report(1, null, "bubble"));
        }

        @Test
        void quantityAndRevenueAddUpPerItem() {
            ShiftReportResponse resp = service.report(1, null, null);
            ReportRow burger = rowFor(resp, 10);
            assertNotNull(burger);
            assertEquals(2, burger.quantity());
            assertEquals(3000, burger.revenueCents());   // (1200+200+100)*2
        }

        @Test
        void addOnsCountedPerUnit_notJustOnce() {
            // Both add-ons (200+100=300) must be multiplied by qty=2, not added once.
            ShiftReportResponse resp = service.report(1, null, null);
            assertEquals(3000, rowFor(resp, 10).revenueCents());   // (1200+300)*2
        }

        @Test
        void sortByQuantity_correctRankOrder() {
            ShiftReportResponse resp = service.report(1, "quantity", null);
            assertEquals(1, rowFor(resp, 20).rank());   // Soda  qty=3
            assertEquals(2, rowFor(resp, 10).rank());   // Burger qty=2
            assertEquals(3, rowFor(resp, 30).rank());   // Salad  qty=1
        }

        @Test
        void sortByRevenue_correctRankOrder() {
            ShiftReportResponse resp = service.report(1, "revenue", null);
            assertEquals(1, rowFor(resp, 10).rank());   // Burger rev=3000
            assertEquals(2, rowFor(resp, 20).rank());   // Soda   rev=900
            assertEquals(3, rowFor(resp, 30).rank());   // Salad  rev=800
        }

        @Test
        void insertionAndMerge_sameOrderForQuantity() {
            ShiftReportResponse merge     = service.report(1, "quantity", "merge");
            ShiftReportResponse insertion = service.report(1, "quantity", "insertion");
            assertEquals(merge.rows().length, insertion.rows().length);
            for (int i = 0; i < merge.rows().length; i++) {
                assertEquals(merge.rows()[i].menuItemId(), insertion.rows()[i].menuItemId());
            }
        }

        @Test
        void insertionAndMerge_sameOrderForRevenue() {
            ShiftReportResponse merge     = service.report(1, "revenue", "merge");
            ShiftReportResponse insertion = service.report(1, "revenue", "insertion");
            for (int i = 0; i < merge.rows().length; i++) {
                assertEquals(merge.rows()[i].menuItemId(), insertion.rows()[i].menuItemId());
            }
        }

        @Test
        void paidCheckCountIsDistinctChecks() {
            assertEquals(2, service.report(1, null, null).paidCheckCount());
        }

        @Test
        void paidTotalCentsIsSumOfAllRevenues() {
            assertEquals(4700, service.report(1, null, null).paidTotalCents());   // 3000+900+800
        }

        @Test
        void shiftMetadataInResponse() {
            ShiftReportResponse resp = service.report(1, null, null);
            assertEquals(1, resp.shiftId());
            assertEquals("Brunch", resp.shiftName());
            assertEquals("OPEN", resp.status());
            assertEquals("quantity", resp.sortBy());
            assertEquals("merge", resp.algorithm());
        }

        @Test
        void emptyShift_zeroRowsAndTotals() {
            ShiftReportResponse resp = service.report(FakeShiftRepository.CLOSED_SHIFT_ID, null, null);
            assertEquals(0, resp.rows().length);
            assertEquals(0, resp.paidCheckCount());
            assertEquals(0, resp.paidTotalCents());
        }
    }

    // ======================================================================
    @Nested
    class SortTimingEndpoint {

        @Test
        void unknownShift_404() {
            error(404, ErrorCodes.SHIFT_NOT_FOUND,
                    () -> service.sortTiming(FakeShiftRepository.MISSING_SHIFT_ID, null));
        }

        @Test
        void zeroSize_400() {
            error(400, ErrorCodes.VALIDATION_FAILED, () -> service.sortTiming(1, "0"));
        }

        @Test
        void oversizedEntry_400() {
            error(400, ErrorCodes.VALIDATION_FAILED, () -> service.sortTiming(1, "20001"));
        }

        @Test
        void maxSize_allowed() {
            assertDoesNotThrow(() -> service.sortTiming(1, "20000"));
        }

        @Test
        void nonIntegerSize_400() {
            error(400, ErrorCodes.VALIDATION_FAILED, () -> service.sortTiming(1, "abc"));
        }

        @Test
        void defaultSizes_returnsBothAlgorithmsForEachDataSet() {
            // realRows (3 items) + 100 + 1000 + 10000 = 4 data sets × 2 algorithms = 8
            SortTiming[] timings = service.sortTiming(1, null);
            assertEquals(8, timings.length);
        }

        @Test
        void customSizes_correctNumberOfRows() {
            // realRows + 100 + 500 = 3 data sets × 2 algorithms = 6
            SortTiming[] timings = service.sortTiming(1, "100,500");
            assertEquals(6, timings.length);
        }

        @Test
        void timingsNameBothAlgorithms() {
            SortTiming[] timings = service.sortTiming(1, "100");
            boolean hasInsertion = false, hasMerge = false;
            for (SortTiming t : timings) {
                if ("insertion".equals(t.algorithm())) {
                    hasInsertion = true;
                }
                if ("merge".equals(t.algorithm())) {
                    hasMerge = true;
                }
            }
            assert hasInsertion;
            assert hasMerge;
        }

        @Test
        void realRowsAreFirstDataSet() {
            // Real rows have 3 items (Burger, Soda, Salad). The first two timings
            // in the result correspond to the real data set.
            SortTiming[] timings = service.sortTiming(1, "100");
            assertEquals(3, timings[0].itemCount());   // insertion on real rows
            assertEquals(3, timings[1].itemCount());   // merge on real rows
        }
    }
}
