package com.bizkit.adt.stack;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LinkedStackTest {

    private StackInterface<String> stack;

    @BeforeEach
    void setUp() {
        stack = new LinkedStack<>();
    }

    @Test
    void newStackIsEmpty() {
        assertTrue(stack.isEmpty());
        assertEquals(0, stack.size());
    }

    @Test
    void popOnEmptyStackThrows() {
        assertThrows(StackUnderflowException.class, () -> stack.pop());
    }

    @Test
    void peekOnEmptyStackThrows() {
        assertThrows(StackUnderflowException.class, () -> stack.peek());
    }

    @Test
    void pushingNullIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> stack.push(null));
        assertTrue(stack.isEmpty());
    }

    @Test
    void entriesComeOutLastInFirstOut() {
        stack.push("Caesar");
        stack.push("parm");
        stack.push("carbonara");
        assertEquals("carbonara", stack.pop());
        assertEquals("parm", stack.pop());
        assertEquals("Caesar", stack.pop());
        assertTrue(stack.isEmpty());
    }

    @Test
    void peekDoesNotRemove() {
        stack.push("tiramisu");
        assertEquals("tiramisu", stack.peek());
        assertEquals("tiramisu", stack.peek());
        assertEquals(1, stack.size());
    }

    @Test
    void sizeTracksMixedOperations() {
        stack.push("a");
        stack.push("b");
        stack.pop();
        stack.push("c");
        stack.push("d");
        assertEquals(3, stack.size());
        assertFalse(stack.isEmpty());
    }

    @Test
    void clearEmptiesAndStackIsReusable() {
        stack.push("a");
        stack.push("b");
        stack.clear();
        assertTrue(stack.isEmpty());
        assertEquals(0, stack.size());
        assertThrows(StackUnderflowException.class, () -> stack.pop());
        stack.push("c");
        assertEquals("c", stack.peek());
        assertEquals(1, stack.size());
    }

    @Test
    void popAfterEmptyingThrowsAgain() {
        stack.push("only");
        stack.pop();
        assertThrows(StackUnderflowException.class, () -> stack.pop());
        assertEquals(0, stack.size());
    }

    // A long chain, to check nothing gets lost or comes out in the wrong order.
    @Test
    void handlesManyEntries() {
        for (int i = 0; i < 10_000; i++) {
            stack.push("item" + i);
        }
        assertEquals(10_000, stack.size());
        for (int i = 9_999; i >= 0; i--) {
            assertEquals("item" + i, stack.pop());
        }
        assertTrue(stack.isEmpty());
    }
}
