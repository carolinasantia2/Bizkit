package com.bizkit.undo;

// Where one order item was before an action and where it ended up (section 5.2).
// Positions are 0-based, the same as ListInterface and ORDER_ITEM.positionInCourse.
//
// For a course move the item stays on its check, so toCheckId is the same as
// fromCheckId. ADD_ITEM and REMOVE_ITEM have no destination: the "from" fields
// say where the item was added or removed, and toCheckId and toCourseId are NONE.
//
// previousMovedFrom is the item's movedFrom tag before this action, or null.
// Undo puts it back, so undoing a second move brings back "Merged from Table 2"
// instead of clearing the tag.
public record ItemMove(
        int orderItemId,
        int fromCheckId,
        int fromCourseId,
        int fromPosition,
        int toCheckId,
        int toCourseId,
        String previousMovedFrom) {

    // Goes in a "to" field that has no value.
    public static final int NONE = -1;

    // The two "to" fields go together. Either both are NONE or both are real IDs.
    public ItemMove {
        requireId(orderItemId, "orderItemId");
        requireId(fromCheckId, "fromCheckId");
        requireId(fromCourseId, "fromCourseId");
        if (fromPosition < 0) {
            throw new IllegalArgumentException("fromPosition must be 0 or more, was " + fromPosition);
        }
        boolean noTarget = toCheckId == NONE && toCourseId == NONE;
        if (!noTarget) {
            requireId(toCheckId, "toCheckId");
            requireId(toCourseId, "toCourseId");
        }
    }

    // For an item that moved to another course, another check, or both.
    public static ItemMove moved(int orderItemId, int fromCheckId, int fromCourseId, int fromPosition,
                                 int toCheckId, int toCourseId, String previousMovedFrom) {
        return new ItemMove(orderItemId, fromCheckId, fromCourseId, fromPosition,
                toCheckId, toCourseId, previousMovedFrom);
    }

    // For ADD_ITEM and REMOVE_ITEM, where the item stays put and has no destination.
    public static ItemMove inPlace(int orderItemId, int checkId, int courseId, int position) {
        return new ItemMove(orderItemId, checkId, courseId, position, NONE, NONE, null);
    }

    // False for ADD_ITEM and REMOVE_ITEM. Checking toCheckId is enough because
    // the constructor keeps both "to" fields in step.
    public boolean hasTarget() {
        return toCheckId != NONE;
    }

    // Real IDs are always positive, so 0 or a negative number means it was never set.
    private static void requireId(int value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + " must be a positive ID, was " + value);
        }
    }
}
