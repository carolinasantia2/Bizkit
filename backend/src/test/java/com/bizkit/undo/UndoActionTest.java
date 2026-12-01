package com.bizkit.undo;

import com.bizkit.common.model.ItemStatus;
import com.bizkit.common.model.OrderItem;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UndoActionTest {

    // Check 3 on Table 2. Apps (course 1) holds Caesar (item 7) and
    // Mains (course 2) holds parm (item 8) and carbonara (item 9).
    private static ItemMove parmToApps() {
        return ItemMove.moved(8, 3, 2, 0, 3, 1, null);
    }

    private static ItemMove carbonaraToApps() {
        return ItemMove.moved(9, 3, 2, 1, 3, 1, null);
    }

    @Test
    void openCheckTouchesOnlyTheNewCheck() {
        UndoAction a = UndoAction.openCheck("Opened Check 2", 15);
        assertEquals(UndoType.OPEN_CHECK, a.getType());
        assertEquals(0, a.getMoveCount());
        assertEquals(15, a.getCreatedCheckId());
        assertArrayEquals(new int[] {15}, a.getTouchedCheckIds());
    }

    @Test
    void addItemRecordsWhereItWasAdded() {
        UndoAction a = UndoAction.addItem("Added Classic Burger", ItemMove.inPlace(20, 3, 2, 2));
        assertEquals(UndoType.ADD_ITEM, a.getType());
        ItemMove m = a.getMoves()[0];
        assertEquals(2, m.fromPosition());
        assertEquals(ItemMove.NONE, m.toCheckId());
        assertArrayEquals(new int[] {3}, a.getTouchedCheckIds());
    }

    private static OrderItem fries() {
        return new OrderItem(21, 3, 121, "Fries", 2, 1, 500, null,
                ItemStatus.HELD, null, java.time.LocalDateTime.of(2026, 12, 4, 11, 5));
    }

    @Test
    void removeItemKeepsTheRemovedItem() {
        OrderItem fries = fries();
        UndoAction a = UndoAction.removeItem("Removed Fries", ItemMove.inPlace(21, 3, 2, 1), fries);
        assertSame(fries, a.getRemovedItem());
        assertThrows(IllegalArgumentException.class,
                () -> UndoAction.removeItem("Removed Fries", ItemMove.inPlace(21, 3, 2, 1), null));
    }

    @Test
    void addAndRemoveRejectADestination() {
        assertThrows(IllegalArgumentException.class, () -> UndoAction.addItem("x", parmToApps()));
        assertThrows(IllegalArgumentException.class, () -> UndoAction.removeItem("x", parmToApps(), fries()));
    }

    @Test
    void moveCourseKeepsItsData() {
        UndoAction a = UndoAction.moveCourse("Moved 2 items to Apps",
                new ItemMove[] {parmToApps(), carbonaraToApps()});
        assertEquals(UndoType.MOVE_COURSE, a.getType());
        assertEquals("Moved 2 items to Apps", a.getLabel());
        assertEquals(2, a.getMoveCount());
        assertArrayEquals(new int[] {3}, a.getTouchedCheckIds());
        assertNull(a.getRemovedItem());
    }

    @Test
    void moveCourseRejectsChangingCheckOrSameCourse() {
        assertThrows(IllegalArgumentException.class,
                () -> UndoAction.moveCourse("x", new ItemMove[] {ItemMove.moved(8, 3, 2, 0, 4, 1, null)}));
        assertThrows(IllegalArgumentException.class,
                () -> UndoAction.moveCourse("x", new ItemMove[] {ItemMove.moved(8, 3, 2, 0, 3, 2, null)}));
    }

    @Test
    void moveTableThatClosedTheSource() {
        ItemMove parm = ItemMove.moved(8, 3, 2, 0, 7, 2, null);
        ItemMove carbonara = ItemMove.moved(9, 3, 2, 1, 7, 2, null);
        UndoAction a = UndoAction.moveTable("Merged 2 items", new ItemMove[] {parm, carbonara},
                UndoAction.NONE, 3);
        assertEquals(3, a.getClosedCheckId());
        assertArrayEquals(new int[] {3, 7}, a.getTouchedCheckIds());
        assertTrue(a.touches(7));
        assertFalse(a.touches(10));
    }

    @Test
    void moveTableValidatesItsChecks() {
        ItemMove parm = ItemMove.moved(8, 3, 2, 0, 7, 2, null);
        assertThrows(IllegalArgumentException.class,
                () -> UndoAction.moveTable("x", new ItemMove[] {parm}, 99, UndoAction.NONE));
        assertThrows(IllegalArgumentException.class,
                () -> UndoAction.moveTable("x", new ItemMove[] {parm}, UndoAction.NONE, 7));
        assertThrows(IllegalArgumentException.class,
                () -> UndoAction.moveTable("x", new ItemMove[] {ItemMove.moved(8, 3, 2, 0, 7, 1, null)},
                        UndoAction.NONE, UndoAction.NONE));
    }

    @Test
    void splitSendsEveryItemToTheNewCheck() {
        ItemMove toNew = ItemMove.moved(9, 3, 2, 1, 14, 2, null);
        UndoAction a = UndoAction.split("Split 1 item", new ItemMove[] {toNew}, 14);
        assertEquals(14, a.getCreatedCheckId());
        assertArrayEquals(new int[] {3, 14}, a.getTouchedCheckIds());
        ItemMove elsewhere = ItemMove.moved(8, 3, 2, 0, 15, 2, null);
        assertThrows(IllegalArgumentException.class,
                () -> UndoAction.split("x", new ItemMove[] {toNew, elsewhere}, 14));
    }

    @Test
    void restoreOrderIsAscendingByOriginalPosition() {
        // The api.md example: [Caesar, parm, carbonara, tiramisu] with parm (1) and
        // carbonara (2) moved. We pass them in backwards to check the sort.
        UndoAction a = UndoAction.moveCourse("Moved 2 items to Apps",
                new ItemMove[] {carbonaraToApps(), parmToApps()});
        ItemMove[] order = a.movesInRestoreOrder();
        assertEquals(8, order[0].orderItemId());
        assertEquals(9, order[1].orderItemId());
    }

    @Test
    void previousMovedFromIsKept() {
        ItemMove m = ItemMove.moved(8, 7, 2, 0, 3, 2, "Merged from Table 2");
        UndoAction a = UndoAction.moveTable("Moved 1 item", new ItemMove[] {m}, UndoAction.NONE, UndoAction.NONE);
        assertEquals("Merged from Table 2", a.getMoves()[0].previousMovedFrom());
    }

    @Test
    void entryIsImmutable() {
        ItemMove[] moves = {parmToApps(), carbonaraToApps()};
        UndoAction a = UndoAction.moveCourse("Moved 2 items to Apps", moves);
        // Changing the array we passed in, or the copies we get back, must not change the entry.
        moves[0] = null;
        a.getMoves()[1] = null;
        a.getTouchedCheckIds()[0] = 999;
        assertEquals(8, a.getMoves()[0].orderItemId());
        assertEquals(9, a.getMoves()[1].orderItemId());
        assertArrayEquals(new int[] {3}, a.getTouchedCheckIds());
    }

    @Test
    void badInputIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> UndoAction.moveCourse("x", new ItemMove[] {parmToApps(), parmToApps()}));
        assertThrows(IllegalArgumentException.class, () -> UndoAction.moveCourse("x", new ItemMove[0]));
        assertThrows(IllegalArgumentException.class, () -> UndoAction.moveCourse("  ", new ItemMove[] {parmToApps()}));
        assertThrows(IllegalArgumentException.class, () -> UndoAction.openCheck("Opened", 0));
        assertThrows(IllegalArgumentException.class, () -> ItemMove.inPlace(8, 3, 2, -1));
        assertThrows(IllegalArgumentException.class, () -> new ItemMove(8, 3, 2, 0, 3, ItemMove.NONE, null));
    }
}
