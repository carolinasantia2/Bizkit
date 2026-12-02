package com.bizkit.shift;

import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.Shift;

import java.time.LocalDate;
import java.time.LocalDateTime;

// Everything the shift endpoints need from the database. JdbcShiftRepository is the real one;
// tests use FakeShiftRepository.
public interface ShiftRepository {

    // The shift, or null if shiftId doesn't exist.
    Shift findShift(int shiftId);

    // The open shift, or null if there is no open shift.
    Shift findCurrentShift();

    // One row per (order item, add-on) pair on PAID checks counted in this shift.
    // Items with no add-ons appear once with addOnPriceCents = 0.
    // Items with n add-ons appear n times. Aggregation happens in ShiftService.
    ListInterface<SoldLine> soldLinesForShift(int shiftId);

    // True if an EMPLOYEE row with this ID exists.
    boolean employeeExists(int employeeId);

    // Writes one SHIFT_CARRYOVER row for an open check being carried into the next shift.
    void insertCarryover(int shiftId, int checkId, int employeeId, LocalDateTime carriedAt);

    // All PAYMENT.paidAt values for the given shift. Used to compute a safe close time
    // in Java without SQL aggregates (project rule: no GROUP BY / aggregate functions).
    ListInterface<LocalDateTime> paidAtForShift(int shiftId);

    // Sets closedAt and closedByEmployeeId on the shift row.
    void closeShift(int shiftId, int employeeId, LocalDateTime closedAt);

    // Inserts a new open shift (ID 0) and returns the ID the database gave it.
    int insertShift(String shiftName, LocalDate businessDate, LocalDateTime openedAt);

    // Runs the work in one transaction: carryover rows, closing and new-shift insert are atomic.
    <T> T inTransaction(Work<T> work);

    // A piece of database work that runs inside one transaction.
    @FunctionalInterface
    interface Work<T> {
        T run();
    }

    // One DB row: everything needed to compute (unitPriceCents + addOnPriceCents) × quantity.
    record SoldLine(int checkId, int orderItemId, int menuItemId, String name,
                    int quantity, int unitPriceCents, int addOnPriceCents) {
    }
}
