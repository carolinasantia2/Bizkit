package com.bizkit.order;

import com.bizkit.common.api.ApiShapes.ChangeResult;
import com.bizkit.order.OrderDtos.AddItemRequest;
import com.bizkit.order.OrderDtos.OpenCheckRequest;
import com.bizkit.order.OrderDtos.SendRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

// POST /checks, POST /checks/{checkId}/items, DELETE /checks/{checkId}/items/{orderItemId}
// and POST /checks/{checkId}/send. Paths are written without /api, which the
// context path adds. All the logic is in OrderService.
@RestController
public class OrderController {

    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping("/checks")
    public ChangeResult openCheck(@RequestBody(required = false) OpenCheckRequest request) {
        return orders.openCheck(request);
    }

    @PostMapping("/checks/{checkId}/items")
    public ChangeResult addItem(@PathVariable int checkId, @RequestBody(required = false) AddItemRequest request) {
        return orders.addItem(checkId, request);
    }

    @DeleteMapping("/checks/{checkId}/items/{orderItemId}")
    public ChangeResult removeItem(@PathVariable int checkId, @PathVariable int orderItemId) {
        return orders.removeItem(checkId, orderItemId);
    }

    @PostMapping("/checks/{checkId}/send")
    public ChangeResult send(@PathVariable int checkId, @RequestBody(required = false) SendRequest request) {
        return orders.send(checkId, request);
    }
}
