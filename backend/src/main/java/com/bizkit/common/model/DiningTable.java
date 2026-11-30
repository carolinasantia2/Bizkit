package com.bizkit.common.model;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;

/**
 * A physical table on the floor (DINING_TABLE) and its open checks.
 *
 * <p>Only OPEN checks are kept here; a check leaves the list when it is paid
 * or closed. Labels come from position: the first open check is "Check 1",
 * the second "Check 2", so a label can change after a merge or split. Code
 * should identify a check by its ID, never by its label.
 */
public class DiningTable {

    private final int tableId;
    private final int tableNumber;
    private final String areaName;
    private final int seatCapacity;
    private final ListInterface<Check> openChecks;

    public DiningTable(int tableId, int tableNumber, String areaName, int seatCapacity) {
        if (tableId <= 0 || tableNumber <= 0) {
            throw new IllegalArgumentException("tableId and tableNumber must be positive.");
        }
        if (areaName == null || areaName.isBlank()) {
            throw new IllegalArgumentException("areaName is required.");
        }
        if (seatCapacity <= 0) {
            throw new IllegalArgumentException("seatCapacity must be positive, was " + seatCapacity);
        }
        this.tableId = tableId;
        this.tableNumber = tableNumber;
        this.areaName = areaName;
        this.seatCapacity = seatCapacity;
        this.openChecks = new ArrayBasedList<>();
    }

    /** Adds an open check at the end, so it gets the next label. */
    public void addCheck(Check check) {
        if (check == null) {
            throw new IllegalArgumentException("check is required.");
        }
        if (!check.isOpen()) {
            throw new IllegalArgumentException(check + " isn't open, so it doesn't belong on the table.");
        }
        if (check.getTableId() != tableId) {
            throw new IllegalArgumentException(check + " is for table " + check.getTableId()
                    + ", not table " + tableId + ".");
        }
        openChecks.add(check);
    }

    /**
     * Takes a check off the table (paid, closed or moved).
     *
     * @return the removed check, or null if it wasn't on this table
     */
    public Check removeCheck(int checkId) {
        int position = positionOf(checkId);
        return position == -1 ? null : openChecks.remove(position);
    }

    /**
     * Puts a check back at a position, for Undo, so it gets its old label
     * again.
     */
    public void restoreCheck(int position, Check check) {
        if (check == null || !check.isOpen() || check.getTableId() != tableId) {
            throw new IllegalArgumentException("Only an open check for table " + tableId + " can be restored.");
        }
        openChecks.add(position, check);
    }

    /** @return the open check with this ID, or null */
    public Check getCheck(int checkId) {
        int position = positionOf(checkId);
        return position == -1 ? null : openChecks.get(position);
    }

    /** @return the check's 0-based position among the open checks, or -1 */
    public int positionOf(int checkId) {
        int position = 0;
        for (Check check : openChecks) {
            if (check.getCheckId() == checkId) {
                return position;
            }
            position++;
        }
        return -1;
    }

    /** @return "Check 1", "Check 2"..., or null if the check isn't on this table */
    public String getCheckLabel(int checkId) {
        int position = positionOf(checkId);
        return position == -1 ? null : "Check " + (position + 1);
    }

    public int getOpenCheckCount() {
        return openChecks.size();
    }

    /** @return the sum of the open checks' totals */
    public int getOpenTotalCents() {
        int total = 0;
        for (Check check : openChecks) {
            total += check.getTotalCents();
        }
        return total;
    }

    /** @return the open checks in label order (change them through this class) */
    public ListInterface<Check> getOpenChecks() {
        return openChecks;
    }

    public int getTableId() {
        return tableId;
    }

    public int getTableNumber() {
        return tableNumber;
    }

    public String getAreaName() {
        return areaName;
    }

    public int getSeatCapacity() {
        return seatCapacity;
    }

    @Override
    public String toString() {
        return "Table " + tableNumber + " (" + openChecks.size() + " open checks)";
    }
}
