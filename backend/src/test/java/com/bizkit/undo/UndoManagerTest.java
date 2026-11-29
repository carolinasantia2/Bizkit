package com.bizkit.undo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UndoManagerTest {

    private UndoManager manager;

    @BeforeEach
    void setUp() {
        manager = new UndoManager();
    }

    private static UndoAction opened(int checkId) {
        return UndoAction.openCheck("Opened Check " + checkId, checkId);
    }

    @Test
    void newManagerIsEmpty() {
        assertFalse(manager.canUndo());
        assertNull(manager.peekLabel());
        assertNull(manager.peek());
        assertEquals(0, manager.size());
    }

    @Test
    void popOnEmptyThrowsIllegalStateException() {
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> manager.pop());
        assertEquals("There is nothing to undo.", e.getMessage());
    }

    @Test
    void labelIsTheNewestAction() {
        manager.push(opened(1));
        manager.push(UndoAction.addItem("Added Classic Burger", ItemMove.inPlace(20, 1, 2, 0)));
        assertTrue(manager.canUndo());
        assertEquals("Added Classic Burger", manager.peekLabel());
    }

    @Test
    void popReturnsNewestFirst() {
        UndoAction first = opened(1);
        UndoAction second = opened(2);
        UndoAction third = opened(3);
        manager.push(first);
        manager.push(second);
        manager.push(third);
        assertSame(third, manager.pop());
        assertSame(second, manager.pop());
        assertSame(first, manager.pop());
        assertFalse(manager.canUndo());
    }

    @Test
    void peekDoesNotRemove() {
        UndoAction a = opened(1);
        manager.push(a);
        assertSame(a, manager.peek());
        assertSame(a, manager.peek());
        assertEquals(1, manager.size());
    }

    @Test
    void clearEmptiesTheStack() {
        manager.push(opened(1));
        manager.push(opened(2));
        manager.clear();
        assertFalse(manager.canUndo());
        assertNull(manager.peekLabel());
        assertThrows(IllegalStateException.class, () -> manager.pop());
    }

    @Test
    void pushingNullIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> manager.push(null));
        assertEquals(0, manager.size());
    }

    // Split, then a course move. Undo takes back the course move first.
    @Test
    void scenarioUndoMoveThenSplit() {
        manager.push(UndoAction.split("Split 1 item",
                new ItemMove[] {ItemMove.moved(9, 3, 2, 1, 14, 2, null)}, 14));
        manager.push(UndoAction.moveCourse("Moved 1 item to Apps",
                new ItemMove[] {ItemMove.moved(8, 3, 2, 0, 3, 1, null)}));
        assertEquals("Moved 1 item to Apps", manager.peekLabel());
        assertEquals(UndoType.MOVE_COURSE, manager.pop().getType());
        assertEquals("Split 1 item", manager.peekLabel());
        assertEquals(UndoType.SPLIT, manager.pop().getType());
        assertFalse(manager.canUndo());
    }
}
