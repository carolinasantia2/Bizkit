package com.bizkit.undo;

import com.bizkit.common.api.ApiShapes.ChangeResult;
import com.bizkit.order.OrderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

// Adapts OrderService to the UndoTarget interface, the same way FloorUndoTarget
// adapts FloorService. Handles OPEN_CHECK, ADD_ITEM and REMOVE_ITEM.
@Component
public class OrderUndoTarget implements UndoTarget {

    private final OrderService orderService;

    @Autowired
    public OrderUndoTarget(OrderService orderService) {
        this.orderService = orderService;
    }

    @Override
    public boolean isWhereLeft(UndoAction action) {
        return orderService.isWhereLeft(action);
    }

    @Override
    public ChangeResult revert(UndoAction action) {
        return orderService.revert(action);
    }
}
