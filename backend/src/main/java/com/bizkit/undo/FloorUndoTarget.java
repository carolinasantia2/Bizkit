package com.bizkit.undo;

import com.bizkit.common.api.ApiShapes.ChangeResult;
import com.bizkit.common.model.Check;
import com.bizkit.common.model.DiningTable;
import com.bizkit.floor.FloorService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

// Adapts FloorService to the UndoTarget interface and adds the payment-block
// check that the undo endpoints need. Only FloorService's public API is used:
// isWhereLeft, revert, findOpenCheck, findTable and Check.hasPayment.
//
// Order types (OPEN_CHECK, ADD_ITEM, REMOVE_ITEM) are not handled here; the
// UndoService marks them blocked until an order-side adapter is wired up.
@Component
public class FloorUndoTarget implements UndoTarget {

    private final FloorService floorService;

    @Autowired
    public FloorUndoTarget(FloorService floorService) {
        this.floorService = floorService;
    }

    @Override
    public boolean isWhereLeft(UndoAction action) {
        return floorService.isWhereLeft(action);
    }

    @Override
    public ChangeResult revert(UndoAction action) {
        return floorService.revert(action);
    }

    // Returns a "Can't undo: ..." reason if this open check has received a
    // payment (partly paid), or null if it hasn't. A check that has been fully
    // paid is no longer on the floor, so it can't be detected via the public
    // API; UndoService.undo() will surface the 409 from revert in that case.
    public String paymentBlockReason(int checkId) {
        Check open = floorService.findOpenCheck(checkId);
        if (open == null || !open.hasPayment()) {
            return null;
        }
        DiningTable table = floorService.findTable(open.getTableId());
        return "Can't undo: Table " + table.getTableNumber() + " has a payment";
    }
}
