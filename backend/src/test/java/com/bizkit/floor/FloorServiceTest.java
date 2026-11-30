package com.bizkit.floor;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bizkit.common.api.ApiShapes.ChangeResult;
import com.bizkit.common.api.ApiShapes.CheckResponse;
import com.bizkit.common.api.ApiShapes.CourseResponse;
import com.bizkit.common.api.ApiShapes.OrderItemResponse;
import com.bizkit.common.error.ApiException;
import com.bizkit.common.error.ErrorCodes;
import com.bizkit.floor.FloorDtos.MoveTableResponse;
import com.bizkit.floor.FloorDtos.PaymentRequest;
import com.bizkit.floor.FloorDtos.PaymentResponse;
import com.bizkit.floor.FloorDtos.TableSummary;
import com.bizkit.undo.UndoAction;
import com.bizkit.undo.UndoManager;

import java.time.Clock;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * The floor endpoints' logic, run on the demo floor from the seed data:
 * Table 2 (check 3: Caesar; parm and carbonara in Mains), Table 4 (one check),
 * Table 5 (two checks), Table 8 (a held order), Tables 6 and 7 empty.
 */
class FloorServiceTest {

    private FakeFloorRepository repository;
    private UndoManager undo;
    private FloorService floor;

    @BeforeEach
    void setUp() {
        repository = new FakeFloorRepository();
        undo = new UndoManager();
        Clock noonOnDemoDay = Clock.fixed(FakeFloorRepository.DAY.withHour(12).atZone(ZoneId.systemDefault()).toInstant(),
                ZoneId.systemDefault());
        floor = new FloorService(repository, undo, noonOnDemoDay);
    }

    // ---------- helpers ----------

    private static ApiException error(int status, String code, Runnable call) {
        ApiException e = assertThrows(ApiException.class, call::run);
        assertEquals(code, e.getCode());
        assertEquals(status, e.getStatus().value());
        return e;
    }

    private CheckResponse checkOn(int tableId, int checkId) {
        for (CheckResponse check : floor.getChecks(tableId)) {
            if (check.checkId() == checkId) {
                return check;
            }
        }
        return null;
    }

    /** The item names in one course of a check, e.g. "Chicken parm, Carbonara". */
    private static String names(CheckResponse check, int courseId) {
        StringBuilder text = new StringBuilder();
        for (CourseResponse course : check.courses()) {
            if (course.courseId() == courseId) {
                for (OrderItemResponse item : course.items()) {
                    text.append(text.isEmpty() ? "" : ", ").append(item.name());
                }
            }
        }
        return text.toString();
    }

    private static OrderItemResponse item(CheckResponse check, int orderItemId) {
        for (CourseResponse course : check.courses()) {
            for (OrderItemResponse item : course.items()) {
                if (item.orderItemId() == orderItemId) {
                    return item;
                }
            }
        }
        return null;
    }

    private static PaymentRequest card(int amountCents) {
        return new PaymentRequest("CARD", amountCents, 0, "4242", "A1B2C3", null);
    }

    // ---------- GET /tables and GET /tables/{tableId}/checks ----------

    @Nested
    class Reading {

        @Test
        void everyTableInNumberOrderWithOpenTotals() {
            TableSummary[] tables = floor.getTables();
            assertEquals(8, tables.length);
            assertEquals(1, tables[0].tableNumber());
            assertEquals(0, tables[0].openCheckCount(), "Table 1's check is paid");
            assertEquals(1, tables[1].openCheckCount());
            assertEquals(5000, tables[1].openTotalCents());
            assertEquals(2, tables[4].openCheckCount());
            assertEquals(7350, tables[4].openTotalCents());
            assertEquals("Patio", tables[4].areaName());
        }

        @Test
        void checksOnATableWithLabelsAndAllCourses() {
            CheckResponse[] checks = floor.getChecks(5);
            assertEquals(2, checks.length);
            assertEquals("Check 1", checks[0].checkLabel());
            assertEquals("Check 2", checks[1].checkLabel());
            assertEquals(3, checks[0].courses().length, "every course is present, even empty ones");
            assertEquals(3000, checks[0].totalCents());
            assertEquals(0, checks[0].paidCents());
            assertEquals(3000, checks[0].balanceCents());
        }

        @Test
        void itemPriceIncludesItsAddOns() {
            OrderItemResponse burger = item(floor.getChecks(4)[0], 10);
            assertEquals(1600, burger.unitPriceCents(), "12.00 + Cheese 1.50 + Avocado 2.50");
            assertEquals(2, burger.addOns().length);
            assertEquals("SENT", burger.status());
        }

        @Test
        void emptyTableHasNoChecksAndUnknownTableIs404() {
            assertEquals(0, floor.getChecks(6).length);
            error(404, ErrorCodes.TABLE_NOT_FOUND, () -> floor.getChecks(99));
        }
    }

    // ---------- POST /checks/{checkId}/items/move-course ----------

    @Nested
    class MoveCourse {

        @Test
        void parmAndCarbonaraMoveToAppsInOneAction() {
            ChangeResult result = floor.moveCourse(3, new int[] { 8, 9 }, 1);
            CheckResponse check = result.checks()[0];
            assertEquals("Caesar salad, Chicken parm, Carbonara", names(check, 1));
            assertEquals("", names(check, 2));
            assertEquals(5000, check.totalCents());
            assertEquals("Moved 2 items to Apps", result.message());
            assertTrue(result.undo().canUndo());
            assertEquals("Moved 2 items to Apps", result.undo().label());
            assertEquals(2, repository.transfersWritten, "one ITEM_TRANSFER row per item");
            assertEquals(1, undo.size(), "the whole move is one Undo entry");
            assertNull(item(check, 8).movedFrom(), "a course move sets no tag");
        }

        @Test
        void itemsAlreadyInTheTargetStayPut() {
            ChangeResult result = floor.moveCourse(3, new int[] { 7, 8 }, 1);
            assertEquals("Caesar salad, Chicken parm", names(result.checks()[0], 1));
            assertEquals("Moved 1 item to Apps", result.message());
        }

        @Test
        void undoPutsThemBackInTheirOldPositions() {
            floor.moveCourse(3, new int[] { 8, 9 }, 1);
            UndoAction entry = undo.pop();
            assertTrue(floor.isWhereLeft(entry));
            ChangeResult undone = floor.revert(entry);
            assertEquals("Caesar salad", names(undone.checks()[0], 1));
            assertEquals("Chicken parm, Carbonara", names(undone.checks()[0], 2));
            assertEquals("Undid: Moved 2 items to Apps", undone.message());
            assertEquals(4, repository.transfersWritten, "undo writes reversing rows");
        }

        @Test
        void errors() {
            error(400, ErrorCodes.VALIDATION_FAILED, () -> floor.moveCourse(3, new int[0], 1));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> floor.moveCourse(3, new int[] { 8, 8 }, 1));
            error(404, ErrorCodes.CHECK_NOT_FOUND, () -> floor.moveCourse(99, new int[] { 8 }, 1));
            error(409, ErrorCodes.CHECK_ALREADY_PAID, () -> floor.moveCourse(1, new int[] { 1 }, 1));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> floor.moveCourse(3, new int[] { 8 }, 9));
            error(404, ErrorCodes.ITEM_NOT_FOUND, () -> floor.moveCourse(3, new int[] { 13 }, 1));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> floor.moveCourse(3, new int[] { 7 }, 1));
            assertEquals(0, undo.size(), "nothing was pushed for a failed request");
        }
    }

    // ---------- POST /items/move-table ----------

    @Nested
    class MoveTable {

        @Test
        void tableWithOneCheckMerges() {
            MoveTableResponse result = floor.moveTable(new int[] { 8, 9 }, 4, null);
            assertEquals("MERGED", result.result());
            assertEquals(2, result.checks().length, "the source check is still open, then the target");
            CheckResponse target = result.checks()[1];
            assertEquals(4, target.checkId());
            assertEquals("Classic Burger, Chicken parm, Carbonara", names(target, 2), "added to the end of their course");
            assertEquals("Merged from Table 2", item(target, 8).movedFrom());
            assertEquals("Merged 2 items into Table 4's check", result.message());
            assertEquals("Merged 2 items", result.undo().label());
            assertEquals(1200, result.checks()[0].totalCents(), "only the Caesar is left on Table 2");
        }

        @Test
        void tableWithSeveralChecksAsksWhichOneAndMovesNothing() {
            MoveTableResponse result = floor.moveTable(new int[] { 8 }, 5, null);
            assertEquals("CHOOSE_CHECK", result.result());
            assertEquals(2, result.options().length);
            assertEquals("Check 1", result.options()[0].checkLabel());
            assertEquals(0, result.checks().length);
            assertEquals("Table 5 has 2 checks. Choose one.", result.message());
            assertEquals(0, undo.size());
            assertEquals(3, floor.getChecks(2)[0].courses().length);
            assertEquals("Chicken parm, Carbonara", names(floor.getChecks(2)[0], 2));
        }

        @Test
        void chosenCheckOnTable5() {
            MoveTableResponse result = floor.moveTable(new int[] { 8 }, 5, 6);
            assertEquals("MERGED", result.result());
            assertEquals("Merged 1 item into Table 5's Check 2", result.message());
        }

        @Test
        void emptyTableGetsANewCheckWithTheSameServerAndGuests() {
            MoveTableResponse result = floor.moveTable(new int[] { 8, 9 }, 6, null);
            assertEquals("NEW_CHECK", result.result());
            CheckResponse created = result.checks()[1];
            assertEquals(8, created.checkId());
            assertEquals("Maya R.", created.serverName());
            assertEquals(3, created.guestCount());
            assertEquals("Check 1", created.checkLabel());
            assertEquals("Moved from Table 2", item(created, 9).movedFrom());
        }

        @Test
        void minusOneMeansANewSeparateCheck() {
            MoveTableResponse result = floor.moveTable(new int[] { 8 }, 4, -1);
            assertEquals("NEW_CHECK", result.result());
            assertEquals(2, floor.getChecks(4).length);
        }

        @Test
        void emptiedSourceIsClosedAndUndoReopensIt() {
            MoveTableResponse result = floor.moveTable(new int[] { 20, 21 }, 4, null);
            assertArrayEquals(new int[] { 7 }, result.removedCheckIds());
            assertEquals(1, result.checks().length);
            assertEquals(0, floor.getChecks(8).length);
            error(409, ErrorCodes.CHECK_CLOSED, () -> floor.split(7, new int[] { 20 }));

            ChangeResult undone = floor.revert(undo.pop());
            assertEquals(1, floor.getChecks(8).length);
            assertEquals("Soda, Avocado toast", names(floor.getChecks(8)[0], 1));
            assertEquals(2, undone.checks().length);
        }

        @Test
        void undoOfANewCheckClosesIt() {
            floor.moveTable(new int[] { 8, 9 }, 6, null);
            ChangeResult undone = floor.revert(undo.pop());
            assertArrayEquals(new int[] { 8 }, undone.removedCheckIds());
            assertEquals(0, floor.getChecks(6).length);
            assertEquals("Chicken parm, Carbonara", names(floor.getChecks(2)[0], 2));
            assertNull(item(floor.getChecks(2)[0], 8).movedFrom(), "the tag goes back to none");
        }

        @Test
        void undoingASecondMoveRestoresTheFirstTag() {
            floor.moveTable(new int[] { 8 }, 4, null);          // "Merged from Table 2"
            floor.moveTable(new int[] { 8 }, 6, null);          // "Moved from Table 4"
            assertEquals("Moved from Table 4", item(floor.getChecks(6)[0], 8).movedFrom());
            floor.revert(undo.pop());
            assertEquals("Merged from Table 2", item(floor.getChecks(4)[0], 8).movedFrom());
        }

        @Test
        void errors() {
            error(400, ErrorCodes.VALIDATION_FAILED, () -> floor.moveTable(new int[] { 8, 10 }, 6, null));
            error(404, ErrorCodes.TABLE_NOT_FOUND, () -> floor.moveTable(new int[] { 8 }, 99, null));
            error(404, ErrorCodes.ITEM_NOT_FOUND, () -> floor.moveTable(new int[] { 999 }, 4, null));
            error(409, ErrorCodes.CHECK_ALREADY_PAID, () -> floor.moveTable(new int[] { 1 }, 4, null));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> floor.moveTable(new int[] { 8 }, 2, null));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> floor.moveTable(new int[] { 8 }, 5, 4));
        }
    }

    // ---------- POST /checks/{checkId}/split ----------

    @Nested
    class Split {

        @Test
        void splitMakesCheck2WithOneGuest() {
            ChangeResult result = floor.split(3, new int[] { 9 });
            assertEquals(2, result.checks().length);
            CheckResponse created = result.checks()[1];
            assertEquals("Check 2", created.checkLabel());
            assertEquals(1, created.guestCount());
            assertEquals("Maya R.", created.serverName());
            assertEquals("Split from Check 1", item(created, 9).movedFrom());
            assertEquals(3150, result.checks()[0].totalCents());
            assertEquals(1850, created.totalCents());
            assertEquals("Split 1 item into Check 2", result.message());
        }

        @Test
        void undoClosesTheNewCheck() {
            floor.split(3, new int[] { 9 });
            ChangeResult undone = floor.revert(undo.pop());
            assertArrayEquals(new int[] { 8 }, undone.removedCheckIds(), "the new check (ID 8) is closed");
            assertEquals(1, floor.getChecks(2).length);
            assertEquals(5000, floor.getChecks(2)[0].totalCents());
        }

        @Test
        void cantSplitOffEveryItem() {
            error(400, ErrorCodes.VALIDATION_FAILED, () -> floor.split(3, new int[] { 7, 8, 9 }));
        }
    }

    // ---------- POST /checks/{checkId}/payments ----------

    @Nested
    class Payments {

        @Test
        void partPaymentKeepsTheCheckOpen() {
            PaymentResponse result = floor.pay(3, card(2000));
            assertEquals(3000, result.payment().remainingCents());
            assertEquals("OPEN", result.checks()[0].status());
            assertEquals(2000, result.checks()[0].paidCents());
            assertEquals(3000, result.checks()[0].balanceCents());
            assertNull(result.warning());
            assertEquals("Paid $20.00 on Check 1. $30.00 still due.", result.message());
        }

        @Test
        void fullPaymentMarksPaidAndWarnsAboutOtherOpenChecks() {
            PaymentResponse result = floor.pay(5, card(3000));
            assertEquals("PAID", result.checks()[0].status());
            assertEquals(0, result.payment().remainingCents());
            assertEquals("Check 1 paid", result.message());
            assertEquals("OTHER_OPEN_CHECKS", result.warning().code());
            assertEquals("Table 5 still has 1 open check.", result.warning().message());
            assertEquals(1, floor.getChecks(5).length, "the paid check leaves the table");
            error(409, ErrorCodes.CHECK_ALREADY_PAID, () -> floor.pay(5, card(100)));
        }

        @Test
        void splitTenderAndCashChange() {
            floor.pay(3, card(2000));
            PaymentResponse cash = floor.pay(3, new PaymentRequest("CASH", 3000, 500, null, null, 4000));
            assertEquals(500, cash.payment().changeDueCents(), "40.00 - 30.00 - 5.00 tip");
            assertEquals("PAID", cash.checks()[0].status());
            assertNull(cash.warning(), "nothing else is open on Table 2");
        }

        @Test
        void paymentsAreNotUndoable() {
            PaymentResponse result = floor.pay(3, card(5000));
            assertFalse(result.undo().canUndo());
            assertEquals(0, undo.size());
        }

        @Test
        void errors() {
            error(400, ErrorCodes.VALIDATION_FAILED, () -> floor.pay(3, new PaymentRequest("GOLD", 100, 0, null, null, null)));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> floor.pay(3, card(0)));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> floor.pay(3, card(5001)));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> floor.pay(3, new PaymentRequest("CARD", 100, 0, null, null, null)));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> floor.pay(3, new PaymentRequest("CARD", 100, 0, "42", "A1", null)));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> floor.pay(3, new PaymentRequest("CASH", 1000, 0, null, null, 900)));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> floor.pay(3, new PaymentRequest("CARD", 100, -1, "4242", "A1", null)));
            error(404, ErrorCodes.CHECK_NOT_FOUND, () -> floor.pay(99, card(100)));
            error(409, ErrorCodes.CHECK_ALREADY_PAID, () -> floor.pay(1, card(100)));
        }
    }

    // ---------- the part-paid rule ----------

    @Nested
    class PartPaid {

        @Test
        void nothingCanBeTakenOffACheckWithAPayment() {
            floor.pay(3, card(2000));
            error(409, ErrorCodes.CHECK_HAS_PAYMENT, () -> floor.moveCourse(3, new int[] { 8 }, 1));
            error(409, ErrorCodes.CHECK_HAS_PAYMENT, () -> floor.moveTable(new int[] { 8 }, 4, null));
            error(409, ErrorCodes.CHECK_HAS_PAYMENT, () -> floor.split(3, new int[] { 8 }));
        }

        @Test
        void mergingIntoAPartPaidCheckIsAllowed() {
            floor.pay(4, card(1000));
            MoveTableResponse result = floor.moveTable(new int[] { 8 }, 4, null);
            assertEquals("MERGED", result.result());
            assertEquals(3350, result.checks()[1].balanceCents(), "24.00 + 19.50 - 10.00 paid");
        }

        @Test
        void undoIntoAPartPaidCheckIsRefused() {
            floor.moveTable(new int[] { 8 }, 4, null);
            floor.pay(4, card(1000));
            error(409, ErrorCodes.CHECK_HAS_PAYMENT, () -> floor.revert(undo.pop()));
        }
    }

    // ---------- Undo: "still where the action left it" ----------

    @Nested
    class StillWhereLeft {

        @Test
        void anItemThatMovedSinceBlocksTheOlderEntry() {
            floor.moveCourse(3, new int[] { 8 }, 1);            // entry A: parm to Apps
            floor.moveTable(new int[] { 8 }, 4, null);          // entry B: parm to Table 4
            undo.pop();                                         // B is skipped
            UndoAction entryA = undo.pop();
            assertFalse(floor.isWhereLeft(entryA));
            error(409, ErrorCodes.UNDO_NOT_POSSIBLE, () -> floor.revert(entryA));
        }

        @Test
        void anUntouchedEntryIsWhereItWasLeft() {
            floor.split(3, new int[] { 9 });
            assertTrue(floor.isWhereLeft(undo.pop()));
        }
    }

    // ---------- saving ----------

    @Test
    void aFailedSaveLeavesTheFloorAsTheDatabaseHasIt() {
        repository.failNextTransfer = true;
        assertThrows(IllegalStateException.class, () -> floor.moveCourse(3, new int[] { 8, 9 }, 1));
        assertEquals(0, undo.size());
        assertEquals("Chicken parm, Carbonara", names(floor.getChecks(2)[0], 2), "reloaded, unchanged");
        assertEquals(2, repository.loads);
    }
}
