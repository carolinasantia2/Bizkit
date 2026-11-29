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

    private final int shiftId;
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
        if (shiftId <= 0) {
            throw new IllegalArgumentException("shiftId must be a positive ID, was " + shiftId);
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

    public boolean isOpen() {
        return closedAt == null;
    }

    /** @return "OPEN" or "CLOSED", the API's status words */
    public String getStatus() {
        return isOpen() ? OPEN : CLOSED;
    }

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
