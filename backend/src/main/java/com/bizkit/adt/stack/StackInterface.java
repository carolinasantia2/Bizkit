package com.bizkit.adt.stack;

// A last-in, first-out stack. Undo keeps one entry per user action on it,
// so the newest action is always the first one undone.
public interface StackInterface<T> {

    // Adds an entry on top. null isn't allowed and throws IllegalArgumentException.
    void push(T newEntry);

    // Removes and returns the top entry.
    // Throws StackUnderflowException if the stack is empty.
    T pop();

    // Returns the top entry but leaves it on the stack.
    // Also throws StackUnderflowException if the stack is empty.
    T peek();

    boolean isEmpty();

    int size();

    void clear();
}
