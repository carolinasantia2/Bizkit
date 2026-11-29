package com.bizkit.common.error;

/**
 * Every error code in docs/api.md, in one place, so nobody types a code by
 * hand. Add a constant here in the same pull request that adds the code to
 * the api.md table.
 */
public final class ErrorCodes {

    // 400
    public static final String VALIDATION_FAILED = "VALIDATION_FAILED";

    // 404
    public static final String TABLE_NOT_FOUND = "TABLE_NOT_FOUND";
    public static final String CHECK_NOT_FOUND = "CHECK_NOT_FOUND";
    public static final String ITEM_NOT_FOUND = "ITEM_NOT_FOUND";
    public static final String MENU_ENTRY_NOT_FOUND = "MENU_ENTRY_NOT_FOUND";
    public static final String NOT_FOUND = "NOT_FOUND";

    // 405
    public static final String METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED";

    // 409
    public static final String CHECK_ALREADY_PAID = "CHECK_ALREADY_PAID";
    public static final String NOTHING_TO_UNDO = "NOTHING_TO_UNDO";
    public static final String SHIFT_ALREADY_CLOSED = "SHIFT_ALREADY_CLOSED";
    public static final String CHECK_CLOSED = "CHECK_CLOSED";

    // 500 / 503
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";
    public static final String DATABASE_UNAVAILABLE = "DATABASE_UNAVAILABLE";

    private ErrorCodes() {
    }
}
