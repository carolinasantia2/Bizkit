package com.bizkit.shift;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.Shift;

import java.time.LocalDate;
import java.time.LocalDateTime;

// In-memory stand-in for the database. Provides two known shifts and a fixed
// set of sold lines for shift 1 (used by report/sortTiming tests), plus a
// separate open shift (CURRENT_SHIFT_ID = 3) with its own sold lines used by
// the summary and close tests.
//
// Shift 1 items (all aggregated by ShiftService, not here):
//   orderItemId=1 (check 1, menuItemId=10 "Burger", qty=2, unit=1200, 2 add-ons 200+100)
//     → lineTotalCents = (1200 + 200 + 100) * 2 = 3000
//   orderItemId=2 (check 1, menuItemId=20 "Soda",   qty=3, unit=300, no add-ons)
//     → lineTotalCents = 300 * 3 = 900
//   orderItemId=3 (check 2, menuItemId=30 "Salad",  qty=1, unit=800, no add-ons)
//     → lineTotalCents = 800 * 1 = 800
//
// paidCheckCount = 2 (checks 1 and 2), paidTotalCents = 3000 + 900 + 800 = 4700
//
// Shift 3 (CURRENT_SHIFT_ID) items — 2 paid checks (201, 202), paidTotalCents = 6100:
//   orderItemId=101 (check 201, menuItemId=10 "Burger", qty=1, unit=1200, addOn=200) → 1400
//   orderItemId=102 (check 201, menuItemId=20 "Soda",   qty=2, unit=300,  no add-ons) → 600
//   orderItemId=103 (check 202, menuItemId=30 "Pasta",  qty=2, unit=1200, no add-ons) → 2400
//   orderItemId=104 (check 202, menuItemId=40 "Wine",   qty=1, unit=1700, no add-ons) → 1700
//   paidTotalCents = 1400 + 600 + 2400 + 1700 = 6100
class FakeShiftRepository implements ShiftRepository {

    static final int KNOWN_SHIFT_ID   = 1;
    static final int CLOSED_SHIFT_ID  = 2;
    static final int CURRENT_SHIFT_ID = 3;
    static final int MISSING_SHIFT_ID = 999;

    static final LocalDate DAY = LocalDate.of(2026, 12, 4);

    // Tracks whether closeShift() has been called, so findCurrentShift() returns null afterwards.
    boolean currentShiftClosed = false;
    // openedAt used for CURRENT_SHIFT_ID; override per test to exercise past/future paths.
    LocalDateTime currentShiftOpenedAt = DAY.atTime(9, 0);
    // Every carryover row written by insertCarryover(): [shiftId, checkId, employeeId].
    final ListInterface<int[]> carryoverRows = new ArrayBasedList<>();
    // The closedAt value passed to closeShift(); used by time-sensitive tests.
    LocalDateTime closedAtTime = null;
    // The ID given to the next inserted shift; starts at 10 to avoid collisions.
    int nextInsertedShiftId = 10;
    // The name of the most recently inserted shift.
    String lastInsertedShiftName = null;
    // paidAt values returned for CURRENT_SHIFT_ID; add entries to simulate future payments.
    final ListInterface<LocalDateTime> paidAtTimes = new ArrayBasedList<>();

    @Override
    public Shift findShift(int shiftId) {
        if (shiftId == KNOWN_SHIFT_ID) {
            return new Shift(KNOWN_SHIFT_ID, "Brunch", DAY, DAY.atTime(9, 0));
        }
        if (shiftId == CLOSED_SHIFT_ID) {
            return new Shift(CLOSED_SHIFT_ID, "Dinner", DAY, DAY.atTime(17, 0),
                    DAY.atTime(23, 0), 1);
        }
        return null;
    }

    @Override
    public Shift findCurrentShift() {
        if (currentShiftClosed) {
            return null;
        }
        return new Shift(CURRENT_SHIFT_ID, "Brunch", DAY, currentShiftOpenedAt);
    }

    @Override
    public ListInterface<SoldLine> soldLinesForShift(int shiftId) {
        ListInterface<SoldLine> lines = new ArrayBasedList<>();
        if (shiftId == KNOWN_SHIFT_ID) {
            // Burger with two add-ons: appears as two rows (one per add-on).
            lines.add(new SoldLine(1, 1, 10, "Burger", 2, 1200, 200));
            lines.add(new SoldLine(1, 1, 10, "Burger", 2, 1200, 100));
            // Soda, no add-ons.
            lines.add(new SoldLine(1, 2, 20, "Soda", 3, 300, 0));
            // Salad from check 2, no add-ons.
            lines.add(new SoldLine(2, 3, 30, "Salad", 1, 800, 0));
        } else if (shiftId == CURRENT_SHIFT_ID) {
            // 2 paid checks (201, 202), paidTotalCents = 6100.
            lines.add(new SoldLine(201, 101, 10, "Burger", 1, 1200, 200)); // (1200+200)×1 = 1400
            lines.add(new SoldLine(201, 102, 20, "Soda",   2,  300,   0)); // 300×2 = 600
            lines.add(new SoldLine(202, 103, 30, "Pasta",  2, 1200,   0)); // 1200×2 = 2400
            lines.add(new SoldLine(202, 104, 40, "Wine",   1, 1700,   0)); // 1700×1 = 1700
        }
        // empty for any other shift
        return lines;
    }

    @Override
    public boolean employeeExists(int employeeId) {
        // Jordan (employeeId=1) is the only employee in the demo data.
        return employeeId == 1;
    }

    @Override
    public void insertCarryover(int shiftId, int checkId, int employeeId, LocalDateTime carriedAt) {
        carryoverRows.add(new int[] { shiftId, checkId, employeeId });
    }

    @Override
    public ListInterface<LocalDateTime> paidAtForShift(int shiftId) {
        if (shiftId == CURRENT_SHIFT_ID) {
            return paidAtTimes;
        }
        return new ArrayBasedList<>();
    }

    @Override
    public void closeShift(int shiftId, int employeeId, LocalDateTime closedAt) {
        currentShiftClosed = true;
        closedAtTime = closedAt;
    }

    @Override
    public int insertShift(String shiftName, LocalDate businessDate, LocalDateTime openedAt) {
        lastInsertedShiftName = shiftName;
        return nextInsertedShiftId++;
    }

    @Override
    public <T> T inTransaction(Work<T> work) {
        return work.run();
    }
}
