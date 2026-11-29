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
    public static final String EMPLOYEE_NOT_FOUND = "EMPLOYEE_NOT_FOUND";
    public static final String SHIFT_NOT_FOUND = "SHIFT_NOT_FOUND";
    // No endpoint at this path at all, as opposed to an ID that doesn't exist.
    public static final String NOT_FOUND = "NOT_FOUND";

    // 405
    public static final String METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED";

    // 409
    public static final String CHECK_ALREADY_PAID = "CHECK_ALREADY_PAID";
    public static final String CHECK_HAS_PAYMENT = "CHECK_HAS_PAYMENT";
    public static final String CHECK_CLOSED = "CHECK_CLOSED";
    public static final String ITEM_UNAVAILABLE = "ITEM_UNAVAILABLE";
    public static final String ITEM_ALREADY_SENT = "ITEM_ALREADY_SENT";
    public static final String NOTHING_TO_UNDO = "NOTHING_TO_UNDO";
    public static final String UNDO_NOT_POSSIBLE = "UNDO_NOT_POSSIBLE";
    public static final String OPEN_CHECKS_REMAIN = "OPEN_CHECKS_REMAIN";
    public static final String SHIFT_ALREADY_CLOSED = "SHIFT_ALREADY_CLOSED";

    // 500
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";

    // 503
    public static final String DATABASE_UNAVAILABLE = "DATABASE_UNAVAILABLE";

    private ErrorCodes() {
    }
}
