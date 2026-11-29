package com.bizkit.undo;

import com.bizkit.adt.stack.LinkedStack;
import com.bizkit.adt.stack.StackInterface;

// The app's one Undo stack, built on our LinkedStack. Each service pushes one
// entry per undoable action. The undo endpoint (issue #16) takes the newest
// entry, checks the paid-check rule and hands it to the service that owns it.
//
// One instance serves every request, so every method is synchronized.
// Without that, two requests at the same time could pop the same entry.
public final class UndoManager implements UndoManagerInterface {

    private final StackInterface<UndoAction> stack;

    public UndoManager() {
        this(new LinkedStack<>());
    }

    // Lets tests pass in their own stack. It has to start empty, or the app
    // would begin with actions nobody actually did.
    UndoManager(StackInterface<UndoAction> stack) {
        if (stack == null) {
            throw new IllegalArgumentException("stack is required.");
        }
        if (!stack.isEmpty()) {
            throw new IllegalArgumentException("The Undo stack must start empty.");
        }
        this.stack = stack;
    }

    @Override
    public synchronized void push(UndoAction action) {
        if (action == null) {
            throw new IllegalArgumentException("action is required.");
        }
        stack.push(action);
    }

    @Override
    public synchronized boolean canUndo() {
        return !stack.isEmpty();
    }

    @Override
    public synchronized String peekLabel() {
        return stack.isEmpty() ? null : stack.peek().getLabel();
    }

    // Returns the newest entry without removing it, or null when empty. The undo
    // endpoint uses it to see if the entry is blocked before it pops anything.
    public synchronized UndoAction peek() {
        return stack.isEmpty() ? null : stack.peek();
    }

    // We check for empty ourselves so the message is about Undo, not about the stack.
    @Override
    public synchronized UndoAction pop() {
        if (stack.isEmpty()) {
            throw new IllegalStateException("There is nothing to undo.");
        }
        return stack.pop();
    }

    @Override
    public synchronized void clear() {
        stack.clear();
    }

    public synchronized int size() {
        return stack.size();
    }
}
