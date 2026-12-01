package com.bizkit.undo;

import com.bizkit.common.model.OrderItem;

// One entry on the Undo stack (docs/api.md, section 5.2). Every undoable action
// pushes exactly one UndoAction, no matter how many items it changed.
//
// Build entries with the factory for the action type. Each factory checks the
// fields that action needs, so a bad entry fails when it's made instead of
// later, when someone presses Undo.
//
// Entries are immutable. Arrays are copied on the way in and on the way out,
// so nothing can change an entry while it sits on the stack. We use plain
// arrays here, not java.util collections.
public final class UndoAction {

    // Goes in an int field that has no value.
    public static final int NONE = -1;

    private final UndoType type;
    private final String label;
    private final ItemMove[] moves;
    private final int createdCheckId;
    private final int closedCheckId;
    // Every check this action involved, each listed once. POST /undo needs it for
    // the paid-check rule: if any of these checks has a payment now, the entry
    // can't be undone. Working it out once here saves the endpoint from going
    // through the moves every time.
    private final int[] touchedCheckIds;
    // Only set for REMOVE_ITEM. We keep a reference, which is safe because a
    // removed item is HELD and out of every list.
    private final OrderItem removedItem;

    private UndoAction(UndoType type, String label, ItemMove[] moves,
                       int createdCheckId, int closedCheckId, OrderItem removedItem) {
        if (type == null) {
            throw new IllegalArgumentException("type is required.");
        }
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("label is required; it is the Snackbar and Undo button text.");
        }
        this.type = type;
        this.label = label;
        this.moves = copyAndCheck(moves);
        this.createdCheckId = createdCheckId;
        this.closedCheckId = closedCheckId;
        this.removedItem = removedItem;
        this.touchedCheckIds = collectTouchedChecks(this.moves, createdCheckId, closedCheckId);
    }

    // ---------- factories, one per UndoType ----------

    // OPEN_CHECK: a new, empty check. Undo closes it, but only if it's still empty.
    public static UndoAction openCheck(String label, int createdCheckId) {
        requireId(createdCheckId, "createdCheckId");
        return new UndoAction(UndoType.OPEN_CHECK, label, new ItemMove[0], createdCheckId, NONE, null);
    }

    // ADD_ITEM: the move records where the item was added. Undo removes it from there.
    public static UndoAction addItem(String label, ItemMove addedAt) {
        requireInPlace(addedAt, "ADD_ITEM");
        return new UndoAction(UndoType.ADD_ITEM, label, new ItemMove[] {addedAt}, NONE, NONE, null);
    }

    // REMOVE_ITEM: the move records where the item was removed from, and
    // removedItem is the item itself, held here until Undo puts it back.
    public static UndoAction removeItem(String label, ItemMove removedFrom, OrderItem removedItem) {
        requireInPlace(removedFrom, "REMOVE_ITEM");
        if (removedItem == null) {
            throw new IllegalArgumentException("REMOVE_ITEM needs a copy of the removed item.");
        }
        return new UndoAction(UndoType.REMOVE_ITEM, label, new ItemMove[] {removedFrom}, NONE, NONE, removedItem);
    }

    // MOVE_COURSE: items stay on the same check and only change course.
    public static UndoAction moveCourse(String label, ItemMove[] moves) {
        requireTargets(moves);
        for (ItemMove move : moves) {
            if (move.toCheckId() != move.fromCheckId()) {
                throw new IllegalArgumentException("A course move keeps item " + move.orderItemId() + " on its check.");
            }
            if (move.toCourseId() == move.fromCourseId()) {
                throw new IllegalArgumentException("Item " + move.orderItemId() + " is already in that course.");
            }
        }
        return new UndoAction(UndoType.MOVE_COURSE, label, moves, NONE, NONE, null);
    }

    // MOVE_TABLE: items from one check go to one check on another table.
    // createdCheckId is the new check if the move made one, or NONE if the items
    // were merged into a check that was already there. closedCheckId is the
    // source check if the move emptied and closed it, or NONE.
    public static UndoAction moveTable(String label, ItemMove[] moves, int createdCheckId, int closedCheckId) {
        requireTargets(moves);
        int source = moves[0].fromCheckId();
        int target = moves[0].toCheckId();
        for (ItemMove move : moves) {
            if (move.fromCheckId() != source || move.toCheckId() != target) {
                throw new IllegalArgumentException("All moved items must come from one check and go to one check.");
            }
            if (move.toCourseId() != move.fromCourseId()) {
                throw new IllegalArgumentException("Items keep their course when they move tables.");
            }
        }
        if (source == target) {
            throw new IllegalArgumentException("A table move must change the items' check.");
        }
        if (createdCheckId != NONE && createdCheckId != target) {
            throw new IllegalArgumentException("createdCheckId must be the check the items moved to.");
        }
        if (closedCheckId != NONE && closedCheckId != source) {
            throw new IllegalArgumentException("Only the source check can be closed by a move.");
        }
        return new UndoAction(UndoType.MOVE_TABLE, label, moves, createdCheckId, closedCheckId, null);
    }

    // SPLIT: items from one check go into a new check on the same table.
    public static UndoAction split(String label, ItemMove[] moves, int createdCheckId) {
        requireTargets(moves);
        requireId(createdCheckId, "createdCheckId");
        int source = moves[0].fromCheckId();
        for (ItemMove move : moves) {
            if (move.fromCheckId() != source) {
                throw new IllegalArgumentException("All split items must come from one check.");
            }
            if (move.toCheckId() != createdCheckId) {
                throw new IllegalArgumentException("Every split item must go to the new check.");
            }
            if (move.toCourseId() != move.fromCourseId()) {
                throw new IllegalArgumentException("Split items keep their course.");
            }
        }
        return new UndoAction(UndoType.SPLIT, label, moves, createdCheckId, NONE, null);
    }

    // ---------- getters ----------

    public UndoType getType() {
        return type;
    }

    public String getLabel() {
        return label;
    }

    // Returns a copy, in the order the action recorded them. Empty for OPEN_CHECK.
    public ItemMove[] getMoves() {
        return copyOf(moves);
    }

    public int getMoveCount() {
        return moves.length;
    }

    // NONE if the action didn't create a check.
    public int getCreatedCheckId() {
        return createdCheckId;
    }

    // NONE if the action didn't close a check.
    public int getClosedCheckId() {
        return closedCheckId;
    }

    // Returns a copy so the caller can't change the entry.
    public int[] getTouchedCheckIds() {
        int[] copy = new int[touchedCheckIds.length];
        for (int i = 0; i < copy.length; i++) {
            copy[i] = touchedCheckIds[i];
        }
        return copy;
    }

    public boolean touches(int checkId) {
        for (int id : touchedCheckIds) {
            if (id == checkId) {
                return true;
            }
        }
        return false;
    }

    // The removed OrderItem for REMOVE_ITEM, otherwise null.
    public OrderItem getRemovedItem() {
        return removedItem;
    }

    // The moves in the order Undo should put the items back: grouped by original
    // check and course, then lowest original position first. Each insert then
    // lands below every later one, so all positions end up exactly as they were
    // (section 5.1, "Putting items back"). An entry only holds a few moves, so a
    // simple insertion sort is plenty.
    public ItemMove[] movesInRestoreOrder() {
        ItemMove[] sorted = copyOf(moves);
        for (int i = 1; i < sorted.length; i++) {
            ItemMove current = sorted[i];
            int j = i - 1;
            while (j >= 0 && compareForRestore(sorted[j], current) > 0) {
                sorted[j + 1] = sorted[j];
                j--;
            }
            sorted[j + 1] = current;
        }
        return sorted;
    }

    @Override
    public String toString() {
        return type + " \"" + label + "\"";
    }

    // ---------- helpers ----------

    // Orders by original check, then course, then position.
    private static int compareForRestore(ItemMove a, ItemMove b) {
        if (a.fromCheckId() != b.fromCheckId()) {
            return Integer.compare(a.fromCheckId(), b.fromCheckId());
        }
        if (a.fromCourseId() != b.fromCourseId()) {
            return Integer.compare(a.fromCourseId(), b.fromCourseId());
        }
        return Integer.compare(a.fromPosition(), b.fromPosition());
    }

    // Each move adds at most two checks, plus the created and closed checks, so
    // moves.length * 2 + 2 is always enough room. The result is cut down to fit.
    private static int[] collectTouchedChecks(ItemMove[] moves, int createdCheckId, int closedCheckId) {
        int[] found = new int[moves.length * 2 + 2];
        int count = 0;
        for (ItemMove move : moves) {
            count = addIfMissing(found, count, move.fromCheckId());
            if (move.hasTarget()) {
                count = addIfMissing(found, count, move.toCheckId());
            }
        }
        if (createdCheckId != NONE) {
            count = addIfMissing(found, count, createdCheckId);
        }
        if (closedCheckId != NONE) {
            count = addIfMissing(found, count, closedCheckId);
        }
        int[] result = new int[count];
        for (int i = 0; i < count; i++) {
            result[i] = found[i];
        }
        return result;
    }

    // Adds value unless it's already in the first count slots, and returns the new count.
    private static int addIfMissing(int[] values, int count, int value) {
        for (int i = 0; i < count; i++) {
            if (values[i] == value) {
                return count;
            }
        }
        values[count] = value;
        return count + 1;
    }

    // Copies the array so the caller can't change the entry later through it.
    // Also rejects null moves and the same item showing up twice.
    private static ItemMove[] copyAndCheck(ItemMove[] source) {
        if (source == null) {
            throw new IllegalArgumentException("moves is required; use an empty array for OPEN_CHECK.");
        }
        ItemMove[] copy = new ItemMove[source.length];
        for (int i = 0; i < source.length; i++) {
            if (source[i] == null) {
                throw new IllegalArgumentException("Move " + i + " is null.");
            }
            for (int j = 0; j < i; j++) {
                if (copy[j].orderItemId() == source[i].orderItemId()) {
                    throw new IllegalArgumentException("Item " + source[i].orderItemId() + " appears twice.");
                }
            }
            copy[i] = source[i];
        }
        return copy;
    }

    private static ItemMove[] copyOf(ItemMove[] source) {
        ItemMove[] copy = new ItemMove[source.length];
        for (int i = 0; i < source.length; i++) {
            copy[i] = source[i];
        }
        return copy;
    }

    // Move actions need at least one item, and every item needs a destination.
    private static void requireTargets(ItemMove[] moves) {
        if (moves == null || moves.length == 0) {
            throw new IllegalArgumentException("This action needs at least one moved item.");
        }
        for (ItemMove move : moves) {
            if (move == null) {
                throw new IllegalArgumentException("Moves must not be null.");
            }
            if (!move.hasTarget()) {
                throw new IllegalArgumentException("Item " + move.orderItemId() + " needs a destination.");
            }
        }
    }

    // ADD_ITEM and REMOVE_ITEM record a position, never a destination.
    private static void requireInPlace(ItemMove move, String type) {
        if (move == null) {
            throw new IllegalArgumentException(type + " needs the item's position.");
        }
        if (move.hasTarget()) {
            throw new IllegalArgumentException(type + " records a position, not a destination.");
        }
    }

    private static void requireId(int value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + " must be a positive ID, was " + value);
        }
    }
}
