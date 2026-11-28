package com.bizkit.common.error;

/**
 * The one error body every endpoint returns:
 * {@code { "error": { "code": "CHECK_NOT_FOUND", "message": "Check 42 does not exist." } }}
 */
public record ErrorResponse(ErrorBody error) {

    public record ErrorBody(String code, String message) {
    }

    public static ErrorResponse of(String code, String message) {
        return new ErrorResponse(new ErrorBody(code, message));
    }
}
