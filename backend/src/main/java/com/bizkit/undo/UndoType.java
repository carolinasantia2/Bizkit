package com.bizkit.undo;

// The kinds of action that can be undone.
// The order service pushes the first three and the floor service pushes the rest.

public enum UndoType {
    // A new, empty check was opened.
    OPEN_CHECK,
    // An item was added to a check.
    ADD_ITEM,
    // A held item was taken off a check.
    REMOVE_ITEM,
    // Items on one check moved to a different course.
    MOVE_COURSE,
    // Items moved to another table, either merged into a check there or into a new one.
    MOVE_TABLE,
    // Items moved into a new check on the same table.
    SPLIT
}
