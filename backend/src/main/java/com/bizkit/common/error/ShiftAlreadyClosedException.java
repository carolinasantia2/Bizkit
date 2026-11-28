package com.bizkit.common.error;

import org.springframework.http.HttpStatus;

/** 409 SHIFT_ALREADY_CLOSED: something tried to change a closed shift. */
public class ShiftAlreadyClosedException extends ApiException {

    private static final long serialVersionUID = 1L;

    public ShiftAlreadyClosedException(int shiftId) {
        super(HttpStatus.CONFLICT, ErrorCodes.SHIFT_ALREADY_CLOSED, "Shift " + shiftId + " is already closed.");
    }
}
