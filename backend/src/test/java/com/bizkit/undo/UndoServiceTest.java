package com.bizkit.undo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bizkit.common.api.ApiShapes.ChangeResult;
import com.bizkit.common.api.ApiShapes.UndoState;
import com.bizkit.common.error.ApiException;
import com.bizkit.common.error.ErrorCodes;
import com.bizkit.floor.FakeFloorRepository;
import com.bizkit.floor.FloorDtos;
import com.bizkit.floor.FloorService;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * UndoService logic: state, undo and skip across the full range of stack
 * states. Uses the same demo floor as FloorServiceTest (FakeFloorRepository)
 * so the floor service's revert works without a live database.
 */
class UndoServiceTest {

    // A variant that can be told to fail the next insertTransfer.
    // Extends the public FakeFloorRepository and overrides its public method.
    private static class FailOnceFloorRepository extends FakeFloorRepository {
        boolean failNext = false;

        @Override
        public void insertTransfer(int orderItemId, int fromCheckId, int toCheckId,
                                   int fromCourseId, int toCourseId,
                                   int employeeId, LocalDateTime transferredAt) {
            if (failNext) {
                failNext = false;
                throw new IllegalStateException("Simulated database failure");
            }
            super.insertTransfer(orderItemId, fromCheckId, toCheckId, fromCourseId, toCourseId,
                    employeeId, transferredAt);
        }
    }

    private FailOnceFloorRepository repository;
    private UndoManager undoManager;
    private FloorService floor;
    private UndoService service;

    @BeforeEach
    void setUp() {
        repository = new FailOnceFloorRepository();
        undoManager = new UndoManager();
        // 2-arg constructor is public; FloorService.now() uses max(now, openedAt),
        // so timestamps stay valid even when the system clock is behind the demo data.
        floor = new FloorService(repository, undoManager);
        FloorUndoTarget floorTarget = new FloorUndoTarget(floor);
        service = new UndoService(undoManager, floorTarget);
        // Trigger load so the floor is ready before tests that push entries manually.
        floor.getTables();
    }

    // Helper: a move-course entry that says items 8 and 9 moved to course 1
    // of check 3. Used in blocked-state tests that don't need the floor to
    // actually reflect the move.
    private static UndoAction staleCourseMove() {
        ItemMove[] moves = {
            ItemMove.moved(8, 3, 2, 0, 3, 1, null),
            ItemMove.moved(9, 3, 2, 1, 3, 1, null)
        };
        return UndoAction.moveCourse("Moved 2 items to Apps", moves);
    }

    private static ApiException conflict(String expectedCode, Runnable call) {
        ApiException e = assertThrows(ApiException.class, call::run);
        assertEquals(expectedCode, e.getCode());
        assertEquals(409, e.getStatus().value());
        return e;
    }

    // ======================================================================
    // state()
    // ======================================================================

    @Nested
    class StateTests {

        @Test
        void emptyStack_canUndoFalse_labelNull_notBlocked() {
            UndoState s = service.state();
            assertFalse(s.canUndo());
            assertNull(s.label());
            assertFalse(s.blocked());
            assertNull(s.blockedReason());
        }

        @Test
        void topEntryLabel_canUndoTrue_notBlocked() {
            // Items 8 and 9 start in course 2 (Mains). Moving them to course 1 (Apps)
            // puts them at toCourse=1, so isWhereLeft returns true.
            floor.moveCourse(3, new int[]{8, 9}, 1);

            UndoState s = service.state();
            assertTrue(s.canUndo());
            assertEquals("Moved 2 items to Apps", s.label());
            assertFalse(s.blocked());
            assertNull(s.blockedReason());
        }

        @Test
        void blockedByPayment_canUndoFalse_blockedTrue_reasonMentionsTable() {
            // Push an entry that touches check 3, then add a partial payment.
            undoManager.push(staleCourseMove());
            floor.pay(3, new FloorDtos.PaymentRequest("CASH", 1000, 0, null, null, 2000));

            UndoState s = service.state();
            assertFalse(s.canUndo());
            assertTrue(s.blocked());
            // Check 3 is on table 2.
            assertEquals("Can't undo: Table 2 has a payment", s.blockedReason());
        }

        @Test
        void blockedByItemMoved_isWhereLeftFalse_reasonMentionsItem() {
            // The stale entry says items 8 and 9 are in course 1, but they are
            // still in course 2 (Mains), so isWhereLeft returns false.
            undoManager.push(staleCourseMove());

            UndoState s = service.state();
            assertFalse(s.canUndo());
            assertTrue(s.blocked());
            assertEquals("Can't undo: an item has moved since", s.blockedReason());
        }

        @Test
        void blockedByNoOrderService_openCheckType() {
            // OPEN_CHECK has no service wired up yet.
            // Check ID 100 doesn't exist in the fake, so there's no payment block first.
            undoManager.push(UndoAction.openCheck("Opened Check 100", 100));

            UndoState s = service.state();
            assertFalse(s.canUndo());
            assertTrue(s.blocked());
            assertEquals("Can't undo: order editing is not yet available", s.blockedReason());
        }
    }

    // ======================================================================
    // undo()
    // ======================================================================

    @Nested
    class UndoTests {

        @Test
        void emptyStack_throwsNothingToUndo() {
            conflict(ErrorCodes.NOTHING_TO_UNDO, () -> service.undo());
        }

        @Test
        void blockedByPayment_discardsEntryAndThrowsCheckHasPayment() {
            undoManager.push(staleCourseMove());
            floor.pay(3, new FloorDtos.PaymentRequest("CASH", 1000, 0, null, null, 2000));

            conflict(ErrorCodes.CHECK_HAS_PAYMENT, () -> service.undo());
            // Entry should be gone.
            assertFalse(undoManager.canUndo());
        }

        @Test
        void blockedByItemMoved_discardsEntryAndThrowsUndoNotPossible() {
            undoManager.push(staleCourseMove());

            conflict(ErrorCodes.UNDO_NOT_POSSIBLE, () -> service.undo());
            assertFalse(undoManager.canUndo());
        }

        @Test
        void routesToFloorRevertAndPops_returnsChangeResult() {
            // Real move: items 8 and 9 go from Mains (course 2) to Apps (course 1).
            floor.moveCourse(3, new int[]{8, 9}, 1);
            assertTrue(undoManager.canUndo());

            ChangeResult result = service.undo();

            // Entry popped.
            assertFalse(undoManager.canUndo());
            // Message from FloorService.revert.
            assertEquals("Undid: Moved 2 items to Apps", result.message());
            // The undo field in the result matches the state AFTER the pop.
            assertFalse(result.undo().canUndo());
        }

        @Test
        void failedRevert_leavesEntryOnStack() {
            floor.moveCourse(3, new int[]{8, 9}, 1);
            repository.failNext = true;

            assertThrows(RuntimeException.class, () -> service.undo());
            // The entry must still be there so it can be retried or skipped.
            assertTrue(undoManager.canUndo());
        }
    }

    // ======================================================================
    // skip()
    // ======================================================================

    @Nested
    class SkipTests {

        @Test
        void emptyStack_throwsNothingToUndo() {
            conflict(ErrorCodes.NOTHING_TO_UNDO, () -> service.skip());
        }

        @Test
        void unblockedEntry_throwsUndoNotPossible() {
            // A real move puts items in the right position, so not blocked.
            floor.moveCourse(3, new int[]{8, 9}, 1);

            conflict(ErrorCodes.UNDO_NOT_POSSIBLE, () -> service.skip());
            // Entry must still be there; skip didn't pop it.
            assertTrue(undoManager.canUndo());
        }

        @Test
        void blockedEntry_discardsAndReturnsNewState() {
            undoManager.push(staleCourseMove()); // blocked (items not at toCourse)

            UndoState next = service.skip();

            // Entry discarded, stack now empty.
            assertNull(next.label());
            assertFalse(next.canUndo());
            assertFalse(next.blocked());
        }
    }

    // ======================================================================
    // Cross-method: state after undo reflects the next entry
    // ======================================================================

    @Test
    void stateAfterUndoShowsNextEntry() {
        // Push two entries via real moves. Stack after:
        //   top  → "Moved 2 items to Dessert"
        //   below → "Moved 2 items to Apps"
        floor.moveCourse(3, new int[]{8, 9}, 1); // items → course 1 (Apps)
        floor.moveCourse(3, new int[]{8, 9}, 3); // items → course 3 (Dessert)
        assertEquals("Moved 2 items to Dessert", undoManager.peekLabel());

        ChangeResult result = service.undo();

        // After undoing the Dessert move, the Apps move is on top.
        assertEquals("Moved 2 items to Apps", result.undo().label());
        assertTrue(result.undo().canUndo());
        assertFalse(result.undo().blocked());
    }
}
