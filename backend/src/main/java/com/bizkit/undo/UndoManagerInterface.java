package com.bizkit.undo;

// The contract for the Undo stack (docs/api.md, section 5.2).
public interface UndoManagerInterface {

    // Called right after an action succeeds.
    void push(UndoAction action);

    // True if there is at least one entry on the stack.
    boolean canUndo();

    // The top entry's label for the Undo button, or null when the stack is empty.
    String peekLabel();

    // Removes and returns the top entry. Throws IllegalStateException when empty.
    UndoAction pop();

    // Called when the shift closes, so the next shift starts with nothing to undo.
    void clear();
}
