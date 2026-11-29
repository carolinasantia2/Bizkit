package com.bizkit.common.model;

import com.bizkit.common.error.ErrorCodes;
import com.bizkit.common.error.ShiftAlreadyClosedException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShiftTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 4);
    private static final LocalDateTime OPENED = LocalDateTime.of(2026, 12, 4, 9, 0);
    private static final LocalDateTime CLOSED = LocalDateTime.of(2026, 12, 4, 15, 0);

    @Test
    void shiftIdZeroMeansNotSavedYet() {
        Shift shift = new Shift(0, "Dinner", DAY, OPENED);
        assertEquals(0, shift.getShiftId());
        assertTrue(shift.isOpen());
    }

    @Test
    void negativeShiftIdIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Shift(-1, "Dinner", DAY, OPENED));
    }

    @Test
    void savedShiftKeepsItsId() {
        Shift shift = new Shift(1, "Brunch", DAY, OPENED);
        assertEquals(1, shift.getShiftId());
        assertThrows(IllegalStateException.class, () -> shift.assignId(2));
        assertEquals(1, shift.getShiftId());
    }

    @Test
    void assignIdSetsTheRealIdOnlyOnce() {
        // Closing Brunch opens Dinner, which isn't saved until the repository inserts it.
        Shift next = new Shift(0, "Dinner", DAY, CLOSED);
        next.assignId(2);
        assertEquals(2, next.getShiftId());
        assertThrows(IllegalStateException.class, () -> next.assignId(3));
        assertEquals(2, next.getShiftId());
    }

    @Test
    void assignIdRejectsZeroAndNegative() {
        Shift shift = new Shift(0, "Dinner", DAY, OPENED);
        assertThrows(IllegalArgumentException.class, () -> shift.assignId(0));
        assertThrows(IllegalArgumentException.class, () -> shift.assignId(-2));
        assertEquals(0, shift.getShiftId());
    }

    @Test
    void closedByEmployeeIdMustStillBePositive() {
        assertThrows(IllegalArgumentException.class,
                () -> new Shift(0, "Brunch", DAY, OPENED, CLOSED, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new Shift(1, "Brunch", DAY, OPENED, CLOSED, -4));
        Shift open = new Shift(0, "Brunch", DAY, OPENED);
        assertThrows(IllegalArgumentException.class, () -> open.close(0, CLOSED));
        assertTrue(open.isOpen());
    }

    @Test
    void closeRecordsWhoAndWhen() {
        Shift shift = new Shift(1, "Brunch", DAY, OPENED);
        shift.close(4, CLOSED);
        assertFalse(shift.isOpen());
        assertEquals(Shift.CLOSED, shift.getStatus());
        assertEquals(CLOSED, shift.getClosedAt());
        assertEquals(4, shift.getClosedByEmployeeId());
    }

    @Test
    void closingTwiceThrowsShiftAlreadyClosed() {
        Shift shift = new Shift(1, "Brunch", DAY, OPENED);
        shift.close(4, CLOSED);
        ShiftAlreadyClosedException e = assertThrows(ShiftAlreadyClosedException.class,
                () -> shift.close(4, CLOSED.plusMinutes(1)));
        assertEquals(ErrorCodes.SHIFT_ALREADY_CLOSED, e.getCode());
        // The first close stays as it was.
        assertEquals(CLOSED, shift.getClosedAt());
    }

    @Test
    void shiftLoadedAsClosedCantBeClosedAgain() {
        Shift shift = new Shift(1, "Brunch", DAY, OPENED, CLOSED, 4);
        assertThrows(ShiftAlreadyClosedException.class, () -> shift.close(4, CLOSED.plusHours(1)));
    }
}
