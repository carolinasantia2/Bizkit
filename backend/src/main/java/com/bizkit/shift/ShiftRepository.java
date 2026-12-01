package com.bizkit.shift;

import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.Shift;

// Everything the shift endpoints need from the database.JdbcShiftRepository is the real one;
public interface ShiftRepository {

    // The shift, or null if shiftId doesn't exist.
    Shift findShift(int shiftId);

    // One row per (order item, add-on) pair on PAID checks counted in this shift.
    // Items with no add-ons appear once with addOnPriceCents = 0.
    // Items with n add-ons appear n times. The Aggregation happens in ShiftService.
    ListInterface<SoldLine> soldLinesForShift(int shiftId);

    // One DB row: everything needed to compute (unitPriceCents + addOnPriceCents) × quantity.
    record SoldLine(int checkId, int orderItemId, int menuItemId, String name,
                    int quantity, int unitPriceCents, int addOnPriceCents) {
    }
}
