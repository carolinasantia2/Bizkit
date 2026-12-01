package com.bizkit.shift;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.Shift;

import java.time.LocalDate;

// In-memory stand-in for the database. Provides two known shifts and a fixed
// set of sold lines for shift 1, designed so test assertions are predictable.
//
// Shift 1 items (all aggregated by ShiftService, not here):
//   orderItemId=1 (check 1, menuItemId=10 "Burger", qty=2, unit=1200, 2 add-ons 200+100)
//     → lineTotalCents = (1200 + 200 + 100) * 2 = 3000
//   orderItemId=2 (check 1, menuItemId=20 "Soda",   qty=3, unit=300, no add-ons)
//     → lineTotalCents = 300 * 3 = 900
//   orderItemId=3 (check 2, menuItemId=30 "Salad",  qty=1, unit=800, no add-ons)
//     → lineTotalCents = 800 * 1 = 800
//
// paidCheckCount = 2 (checks 1 and 2)
// paidTotalCents = 3000 + 900 + 800 = 4700
class FakeShiftRepository implements ShiftRepository {

    static final int KNOWN_SHIFT_ID   = 1;
    static final int CLOSED_SHIFT_ID  = 2;
    static final int MISSING_SHIFT_ID = 999;

    static final LocalDate DAY = LocalDate.of(2026, 12, 4);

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
    public ListInterface<SoldLine> soldLinesForShift(int shiftId) {
        ListInterface<SoldLine> lines = new ArrayBasedList<>();
        if (shiftId != KNOWN_SHIFT_ID) {
            return lines;   // empty for any other shift
        }
        // Burger with two add-ons: appears as two rows (one per add-on).
        lines.add(new SoldLine(1, 1, 10, "Burger", 2, 1200, 200));
        lines.add(new SoldLine(1, 1, 10, "Burger", 2, 1200, 100));
        // Soda, no add-ons.
        lines.add(new SoldLine(1, 2, 20, "Soda", 3, 300, 0));
        // Salad from check 2, no add-ons.
        lines.add(new SoldLine(2, 3, 30, "Salad", 1, 800, 0));
        return lines;
    }
}
