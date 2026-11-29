package com.bizkit.common.model;

import com.bizkit.common.error.ShiftAlreadyClosedException;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One service period (SHIFT), such as Brunch or Dinner. This version holds the
 * table's own columns. The List of tables and the List of paid checks are added
 * in the Scenario 3 backend task, once the List ADT and the Table and Check
 * classes are on main.
 */
public class Shift {

    public static final String OPEN = "OPEN";
    public static final String CLOSED = "CLOSED";

    // 0 until the shift is saved. The repository then calls assignId with the real ID.
    private int shiftId;
    private final String shiftName;
    private final LocalDate businessDate;
    private final LocalDateTime openedAt;
    private LocalDateTime closedAt;
    private Integer closedByEmployeeId;

    /** Creates an open shift. */
    public Shift(int shiftId, String shiftName, LocalDate businessDate, LocalDateTime openedAt) {
        this(shiftId, shiftName, businessDate, openedAt, null, null);
    }

    /**
     * Creates a shift loaded from the database. closedAt and closedByEmployeeId
     * are both null (open) or both set (closed).
     */
    public Shift(int shiftId, String shiftName, LocalDate businessDate, LocalDateTime openedAt,
                 LocalDateTime closedAt, Integer closedByEmployeeId) {
        // 0 means not saved yet, the same as Check and OrderItem. Negative is never valid.
        if (shiftId < 0) {
            throw new IllegalArgumentException("shiftId must be 0 (not saved) or positive, was " + shiftId);
        }
        if (shiftName == null || shiftName.isBlank() || shiftName.length() > 20) {
            throw new IllegalArgumentException("shiftName is required, up to 20 characters.");
        }
        if (businessDate == null || openedAt == null) {
            throw new IllegalArgumentException("businessDate and openedAt are required.");
        }
        if ((closedAt == null) != (closedByEmployeeId == null)) {
            throw new IllegalArgumentException("closedAt and closedByEmployeeId must both be set or both be null.");
        }
        if (closedAt != null && closedAt.isBefore(openedAt)) {
            throw new IllegalArgumentException("A shift can't close before it opened.");
        }
        if (closedByEmployeeId != null && closedByEmployeeId <= 0) {
            throw new IllegalArgumentException("closedByEmployeeId must be a positive ID.");
        }
        this.shiftId = shiftId;
        this.shiftName = shiftName;
        this.businessDate = businessDate;
        this.openedAt = openedAt;
        this.closedAt = closedAt;
        this.closedByEmployeeId = closedByEmployeeId;
    }

    /** Closes the shift. A closed shift can't be closed again. */
    public void close(int employeeId, LocalDateTime when) {
        if (!isOpen()) {
            throw new ShiftAlreadyClosedException(shiftId);
        }
        if (employeeId <= 0) {
            throw new IllegalArgumentException("employeeId must be a positive ID, was " + employeeId);
        }
        if (when == null || when.isBefore(openedAt)) {
            throw new IllegalArgumentException("The closing time is required and can't be before opening.");
        }
        this.closedAt = when;
        this.closedByEmployeeId = employeeId;
    }

    // Records the ID the database gave this shift on insert. Only allowed once,
    // so a saved shift can't be pointed at a different row.
    public void assignId(int newId) {
        if (shiftId != 0) {
            throw new IllegalStateException("Shift already has ID " + shiftId);
        }
        if (newId <= 0) {
            throw new IllegalArgumentException("newId must be a positive ID, was " + newId);
        }
        this.shiftId = newId;
    }

    public boolean isOpen() {
        return closedAt == null;
    }

    /** @return "OPEN" or "CLOSED", the API's status words */
    public String getStatus() {
        return isOpen() ? OPEN : CLOSED;
    }

    // 0 if not saved yet.
    public int getShiftId() {
        return shiftId;
    }

    public String getShiftName() {
        return shiftName;
    }

    public LocalDate getBusinessDate() {
        return businessDate;
    }

    public LocalDateTime getOpenedAt() {
        return openedAt;
    }

    /** @return the closing time, or null while open */
    public LocalDateTime getClosedAt() {
        return closedAt;
    }

    /** @return who closed it, or null while open */
    public Integer getClosedByEmployeeId() {
        return closedByEmployeeId;
    }

    @Override
    public String toString() {
        return "Shift " + shiftId + " (" + shiftName + ", " + businessDate + ", " + getStatus() + ")";
    }
}
