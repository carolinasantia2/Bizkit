package com.bizkit.undo;

import com.bizkit.common.api.ApiShapes.ChangeResult;

// The contract that every service owning undoable actions must satisfy.
// Floor service implements it now for MOVE_COURSE, MOVE_TABLE and SPLIT.
// The order service will add its own implementation when it's built
// (covering OPEN_CHECK, ADD_ITEM and REMOVE_ITEM).
public interface UndoTarget {

    // True if every item in the entry is still where the action left it.
    // The undo endpoints call this before attempting a revert.
    boolean isWhereLeft(UndoAction action);

    // Reverses the action and returns a ChangeResult. Called only after
    // isWhereLeft returns true and no touched check has a payment.
    ChangeResult revert(UndoAction action);
}
