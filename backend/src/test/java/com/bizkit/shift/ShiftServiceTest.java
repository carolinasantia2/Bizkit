package com.bizkit.shift;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.common.api.ApiShapes.CheckResponse;
import com.bizkit.common.error.ApiException;
import com.bizkit.common.error.ErrorCodes;
import com.bizkit.common.model.ReportRow;
import com.bizkit.common.model.SortTiming;
import com.bizkit.floor.FakeFloorRepository;
import com.bizkit.floor.FloorService;
import com.bizkit.shift.ShiftDtos.ShiftCloseRequest;
import com.bizkit.shift.ShiftDtos.ShiftCloseResponse;
import com.bizkit.shift.ShiftDtos.ShiftReportResponse;
import com.bizkit.shift.ShiftDtos.ShiftSummaryResponse;
import com.bizkit.undo.UndoAction;
import com.bizkit.undo.UndoManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

// Unit tests for ShiftService, run entirely in memory via FakeShiftRepository and
// FakeFloorRepository. The floor seed mirrors the demo data: 5 open checks (3–7) and
// 2 paid checks (1 and 2). Shift 1 (report/sortTiming): paidCheckCount=2, paidTotalCents=4700.
// Shift 3 / CURRENT (summary/close): paidCheckCount=2, paidTotalCents=6100.
class ShiftServiceTest {

    private FakeShiftRepository repo;
    private UndoManager undo;
    private ShiftService service;

    @BeforeEach
    void setUp() {
        repo = new FakeShiftRepository();
        undo = new UndoManager();
        service = new ShiftService(
                repo,
                rows -> new ArrayBasedList<>(),
                new FloorService(new FakeFloorRepository(), undo),
                undo);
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

    // ======================================================================
    @Nested
    class Summary {

        @Test
        void paidCountAndTotal() {
            ShiftSummaryResponse resp = service.summary();
            assertEquals(2, resp.paidCheckCount());
            assertEquals(6100, resp.paidTotalCents());   // from CURRENT_SHIFT_ID soldLines
        }

        @Test
        void openChecksCountFromFloor() {
            // FakeFloorRepository seeds 5 open checks (3, 4, 5, 6, 7).
            assertEquals(5, service.summary().openChecks().length);
        }

        @Test
        void openChecksInTableNumberOrder() {
            // Tables: 2 (c3), 4 (c4), 5 (c5, c6), 8 (c7).
            CheckResponse[] checks = service.summary().openChecks();
            assertEquals(2, checks[0].tableNumber());
            assertEquals(4, checks[1].tableNumber());
            assertEquals(5, checks[2].tableNumber());
            assertEquals(5, checks[3].tableNumber());
            assertEquals(8, checks[4].tableNumber());
        }

        @Test
        void shiftMetadata() {
            ShiftSummaryResponse resp = service.summary();
            assertEquals(FakeShiftRepository.CURRENT_SHIFT_ID, resp.shiftId());
            assertEquals("Brunch", resp.shiftName());
            assertEquals("OPEN", resp.status());
        }
    }

    // ======================================================================
    @Nested
    class Close {

        @Test
        void blankNextShiftName_400() {
            error(400, ErrorCodes.VALIDATION_FAILED,
                    () -> service.close(new ShiftCloseRequest(false, 1, "   ")));
        }

        @Test
        void unknownEmployee_404() {
            error(404, ErrorCodes.EMPLOYEE_NOT_FOUND,
                    () -> service.close(new ShiftCloseRequest(false, 999, "Dinner")));
        }

        @Test
        void openChecksWithCarryOverFalse_409() {
            error(409, ErrorCodes.OPEN_CHECKS_REMAIN,
                    () -> service.close(new ShiftCloseRequest(false, 1, "Dinner")));
        }

        @Test
        void carryOverTrue_returnsClosedShiftId() {
            ShiftCloseResponse resp = service.close(new ShiftCloseRequest(true, 1, "Dinner"));
            assertEquals(FakeShiftRepository.CURRENT_SHIFT_ID, resp.closedShiftId());
        }

        @Test
        void carryOverTrue_returnsNextShiftId() {
            ShiftCloseResponse resp = service.close(new ShiftCloseRequest(true, 1, "Dinner"));
            assertEquals(10, resp.nextShiftId());   // FakeShiftRepository.nextInsertedShiftId = 10
        }

        @Test
        void carryOverTrue_writesOneRowPerOpenCheck() {
            service.close(new ShiftCloseRequest(true, 1, "Dinner"));
            assertEquals(5, repo.carryoverRows.size());   // 5 open checks in FakeFloorRepository
        }

        @Test
        void carryOverTrue_carriedOverCheckIdsLength() {
            ShiftCloseResponse resp = service.close(new ShiftCloseRequest(true, 1, "Dinner"));
            assertEquals(5, resp.carriedOverCheckIds().length);
        }

        @Test
        void carryOverTrue_checksAndRemovedCheckIds() {
            ShiftCloseResponse resp = service.close(new ShiftCloseRequest(true, 1, "Dinner"));
            // Checks stay on their tables (no removals).
            assertEquals(5, resp.checks().length);
            assertEquals(0, resp.removedCheckIds().length);
        }

        @Test
        void carryOverTrue_clearsUndoStack() {
            undo.push(UndoAction.openCheck("Test", 1));
            assertTrue(undo.canUndo());
            service.close(new ShiftCloseRequest(true, 1, "Dinner"));
            assertFalse(undo.canUndo());
        }

        @Test
        void carryOverTrue_messageFormat() {
            ShiftCloseResponse resp = service.close(new ShiftCloseRequest(true, 1, "Dinner"));
            assertEquals("Brunch closed. 5 open checks carried over to Dinner.", resp.message());
        }

        @Test
        void closingTwice_409() {
            service.close(new ShiftCloseRequest(true, 1, "Dinner"));
            error(409, ErrorCodes.SHIFT_ALREADY_CLOSED,
                    () -> service.close(new ShiftCloseRequest(true, 1, "Evening")));
        }

        @Test
        void futureShift_closeTimeIsOpenedAtPlusOneMinute() {
            // A shift opened ahead of today's clock (as demo data can be); closeTime must be
            // openedAt + 1 min so CK_SHIFT_closedAt_after_openedAt is never violated.
            // The date is relative to today, so the test passes on any day it runs.
            LocalDateTime openedAt = LocalDate.now().plusDays(2).atTime(9, 0);
            repo.currentShiftOpenedAt = openedAt;
            service.close(new ShiftCloseRequest(true, 1, "Dinner"));
            assertEquals(openedAt.plusMinutes(1), repo.closedAtTime);
        }

        @Test
        void futurePayments_closeTimeIsPaidAtPlusOneMinute() {
            // A payment at 11:00 on a future date beats openedAt + 1 min; closeTime must be 11:01.
            LocalDateTime openedAt = LocalDate.now().plusDays(2).atTime(9, 0);
            repo.currentShiftOpenedAt = openedAt;
            LocalDateTime paidAt = openedAt.withHour(11);
            repo.paidAtTimes.add(paidAt);
            service.close(new ShiftCloseRequest(true, 1, "Dinner"));
            assertEquals(paidAt.plusMinutes(1), repo.closedAtTime);
        }

        @Test
        void normalCase_closeTimeIsNow() {
            // openedAt in the past → now wins; close must succeed without touching the constraint.
            repo.currentShiftOpenedAt = LocalDateTime.now().minusHours(2).withNano(0);
            LocalDateTime before = LocalDateTime.now().withNano(0);
            service.close(new ShiftCloseRequest(true, 1, "Dinner"));
            LocalDateTime after = LocalDateTime.now().withNano(0);
            assertTrue(!repo.closedAtTime.isBefore(before) && !repo.closedAtTime.isAfter(after));
        }
    }
}
