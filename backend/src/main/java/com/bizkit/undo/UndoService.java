package com.bizkit.undo;

import com.bizkit.common.api.ApiShapes.ChangeResult;
import com.bizkit.common.api.ApiShapes.UndoState;
import com.bizkit.common.error.ApiException;
import com.bizkit.common.error.ErrorCodes;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

// The three undo endpoints' logic (docs/api.md). Owns the dispatch table (which
// service handles which UndoType), the payment-block rule and the safe pop-and-
// revert sequence that keeps the entry if the revert fails.
//
// Floor types (MOVE_COURSE, MOVE_TABLE, SPLIT) go to FloorUndoTarget; order
// types (OPEN_CHECK, ADD_ITEM, REMOVE_ITEM) go to OrderUndoTarget (#14).
@Service
public class UndoService {

    private final UndoManager undoManager;
    private final FloorUndoTarget floorTarget;
    private final UndoTarget orderTarget;

    /**
     * Without an order target: order types show as blocked. Kept for the
     * tests that only exercise the floor side.
     */
    public UndoService(UndoManager undoManager, FloorUndoTarget floorTarget) {
        this(undoManager, floorTarget, null);
    }

    @Autowired
    public UndoService(UndoManager undoManager, FloorUndoTarget floorTarget, OrderUndoTarget orderTarget) {
        this.undoManager = undoManager;
        this.floorTarget = floorTarget;
        this.orderTarget = orderTarget;
    }

    /**
     * The current undo button state. Checks the top entry for every reason it
     * might be blocked without changing the stack.
     */
    public UndoState state() {
        UndoAction top = undoManager.peek();
        if (top == null) {
            return new UndoState(false, null, false, null);
        }
        String reason = blockedReasonOf(top);
        if (reason != null) {
            return new UndoState(false, top.getLabel(), true, reason);
        }
        return new UndoState(true, top.getLabel(), false, null);
    }

    /**
     * Reverses the top entry. If blocked, pops and discards the entry and throws
     * 409. If the revert itself throws for any reason, the entry is pushed back
     * so it isn't lost. The ChangeResult's undo field reflects the stack state
     * after the pop, not the value returned by revert.
     */
    public ChangeResult undo() {
        if (!undoManager.canUndo()) {
            throw ApiException.conflict(ErrorCodes.NOTHING_TO_UNDO, "There is nothing to undo.");
        }
        UndoAction top = undoManager.peek();
        String reason = blockedReasonOf(top);
        if (reason != null) {
            undoManager.pop(); // discard
            String code = isPaymentBlock(top) ? ErrorCodes.CHECK_HAS_PAYMENT : ErrorCodes.UNDO_NOT_POSSIBLE;
            throw ApiException.conflict(code, reason);
        }
        // Safe pop: push back if the revert fails so the entry isn't lost.
        UndoAction action = undoManager.pop();
        try {
            ChangeResult result = targetFor(action).revert(action);
            // state() now reflects what's below the popped entry.
            return new ChangeResult(result.checks(), result.removedCheckIds(), state(), result.message());
        } catch (RuntimeException e) {
            undoManager.push(action);
            throw e;
        }
    }

    /**
     * Discards a blocked entry without reverting it, so the entry below becomes
     * available. The top entry must be blocked; calling this on an unblocked
     * entry is a client error (409 UNDO_NOT_POSSIBLE).
     */
    public UndoState skip() {
        if (!undoManager.canUndo()) {
            throw ApiException.conflict(ErrorCodes.NOTHING_TO_UNDO, "There is nothing to undo.");
        }
        UndoAction top = undoManager.peek();
        if (blockedReasonOf(top) == null) {
            throw ApiException.conflict(ErrorCodes.UNDO_NOT_POSSIBLE,
                    "The top entry isn't blocked; use POST /undo instead.");
        }
        undoManager.pop(); // discard
        return state();
    }

    // Returns the reason the entry is blocked, or null if it isn't.
    private String blockedReasonOf(UndoAction action) {
        for (int checkId : action.getTouchedCheckIds()) {
            String reason = floorTarget.paymentBlockReason(checkId);
            if (reason != null) {
                return reason;
            }
        }
        UndoTarget service = targetFor(action);
        if (service == null) {
            return "Can't undo: order editing is not yet available";
        }
        if (!service.isWhereLeft(action)) {
            return "Can't undo: an item has moved since";
        }
        return null;
    }

    // True if any touched check's payment is what makes the entry blocked.
    // Used to pick the right 409 code when discarding a blocked entry.
    private boolean isPaymentBlock(UndoAction action) {
        for (int checkId : action.getTouchedCheckIds()) {
            if (floorTarget.paymentBlockReason(checkId) != null) {
                return true;
            }
        }
        return false;
    }

    // Returns the UndoTarget for this action type, or null if none is wired up.
    private UndoTarget targetFor(UndoAction action) {
        return switch (action.getType()) {
            case MOVE_COURSE, MOVE_TABLE, SPLIT -> floorTarget;
            case OPEN_CHECK, ADD_ITEM, REMOVE_ITEM -> orderTarget;
        };
    }
}
