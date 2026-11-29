package com.bizkit.common.error;

import org.springframework.http.HttpStatus;

/**
 * An error the API reports on purpose, with the HTTP status and error code
 * from docs/api.md. Services throw it (or a subclass); ApiExceptionHandler
 * turns it into the shared error body.
 */
public class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        if (status == null || code == null || code.isBlank()) {
            throw new IllegalArgumentException("status and code are required.");
        }
        this.status = status;
        this.code = code;
    }

    /** 400 VALIDATION_FAILED: missing or invalid input. */
    public static ApiException validationFailed(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION_FAILED, message);
    }

    /** 404 with a specific code such as CHECK_NOT_FOUND. */
    public static ApiException notFound(String code, String message) {
        return new ApiException(HttpStatus.NOT_FOUND, code, message);
    }

    /** 409 with a specific code such as CHECK_ALREADY_PAID. */
    public static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
