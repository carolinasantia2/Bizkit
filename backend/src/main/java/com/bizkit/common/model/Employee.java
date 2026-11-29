package com.bizkit.common.model;

import java.time.LocalDate;

/**
 * A staff member (EMPLOYEE, with its SERVER and MANAGER subtypes folded in).
 * The hierarchy is overlapping, so one employee can be both a server and a
 * manager; each subtype's own field is set only when its flag is true.
 *
 * <p>posPin and overrideCode are login secrets: never copy them into a DTO.
 */
public final class Employee {

    private final int employeeId;
    private final String firstName;
    private final String lastName;
    private final String posPin;
    private final LocalDate hireDate;
    private final boolean server;
    private final boolean manager;
    private final String serverCode;
    private final String overrideCode;

    /**
     * @param serverCode   initials shown on table tiles; required for servers, null otherwise
     * @param overrideCode approval code; required for managers, null otherwise
     */
    public Employee(int employeeId, String firstName, String lastName, String posPin,
                    LocalDate hireDate, boolean server, boolean manager,
                    String serverCode, String overrideCode) {
        if (employeeId <= 0) {
            throw new IllegalArgumentException("employeeId must be a positive ID, was " + employeeId);
        }
        requireText(firstName, "firstName", 40);
        requireText(lastName, "lastName", 40);
        requireDigits(posPin, "posPin", 4);
        if (hireDate == null) {
            throw new IllegalArgumentException("hireDate is required.");
        }
        if (server) {
            requireText(serverCode, "serverCode", 4);
        } else if (serverCode != null) {
            throw new IllegalArgumentException("Only servers have a serverCode.");
        }
        if (manager) {
            requireText(overrideCode, "overrideCode", 6);
            if (overrideCode.length() != 6) {
                throw new IllegalArgumentException("overrideCode must be exactly 6 characters.");
            }
        } else if (overrideCode != null) {
            throw new IllegalArgumentException("Only managers have an overrideCode.");
        }
        this.employeeId = employeeId;
        this.firstName = firstName;
        this.lastName = lastName;
        this.posPin = posPin;
        this.hireDate = hireDate;
        this.server = server;
        this.manager = manager;
        this.serverCode = serverCode;
        this.overrideCode = overrideCode;
    }

    public int getEmployeeId() {
        return employeeId;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    /** @return the short name shown on checks, e.g. "Maya R." */
    public String getDisplayName() {
        return firstName + " " + lastName.charAt(0) + ".";
    }

    public String getPosPin() {
        return posPin;
    }

    public LocalDate getHireDate() {
        return hireDate;
    }

    public boolean isServer() {
        return server;
    }

    public boolean isManager() {
        return manager;
    }

    /** @return the tile initials, or null if not a server */
    public String getServerCode() {
        return serverCode;
    }

    /** @return the approval code, or null if not a manager */
    public String getOverrideCode() {
        return overrideCode;
    }

    @Override
    public String toString() {
        return "Employee " + employeeId + " (" + getDisplayName() + ")";
    }

    private static void requireText(String value, String name, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required.");
        }
        if (value.length() > maxLength) {
            throw new IllegalArgumentException(name + " is limited to " + maxLength + " characters.");
        }
    }

    private static void requireDigits(String value, String name, int length) {
        if (value == null || value.length() != length) {
            throw new IllegalArgumentException(name + " must be exactly " + length + " digits.");
        }
        for (int i = 0; i < length; i++) {
            if (!Character.isDigit(value.charAt(i))) {
                throw new IllegalArgumentException(name + " must contain digits only.");
            }
        }
    }
}
