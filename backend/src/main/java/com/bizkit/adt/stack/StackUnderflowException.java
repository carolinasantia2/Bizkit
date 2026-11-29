package com.bizkit.adt.stack;

// Thrown when pop or peek is called on an empty stack. Added just to keep the errors of ADT self-contained within it
public class StackUnderflowException extends IllegalStateException {

    public StackUnderflowException(String message) {
        super(message);
    }
}
