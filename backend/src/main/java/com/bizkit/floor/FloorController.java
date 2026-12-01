package com.bizkit.floor;

import com.bizkit.common.api.ApiShapes.ChangeResult;
import com.bizkit.common.api.ApiShapes.CheckResponse;
import com.bizkit.common.error.ApiException;
import com.bizkit.floor.FloorDtos.MoveCourseRequest;
import com.bizkit.floor.FloorDtos.MoveTableRequest;
import com.bizkit.floor.FloorDtos.MoveTableResponse;
import com.bizkit.floor.FloorDtos.PaymentRequest;
import com.bizkit.floor.FloorDtos.PaymentResponse;
import com.bizkit.floor.FloorDtos.SplitRequest;
import com.bizkit.floor.FloorDtos.TableSummary;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * The six floor endpoints from docs/api.md (Scenario 2). Paths are written
 * without /api, which the context path adds. All the logic is in
 * {@link FloorService}; this class only maps requests to it.
 */
@RestController
public class FloorController {

    private final FloorService floor;

    public FloorController(FloorService floor) {
        this.floor = floor;
    }

    @GetMapping("/tables")
    public TableSummary[] tables() {
        return floor.getTables();
    }

    @GetMapping("/tables/{tableId}/checks")
    public CheckResponse[] checks(@PathVariable int tableId) {
        return floor.getChecks(tableId);
    }

    @PostMapping("/checks/{checkId}/items/move-course")
    public ChangeResult moveCourse(@PathVariable int checkId, @RequestBody MoveCourseRequest body) {
        requireBody(body);
        return floor.moveCourse(checkId, body.orderItemIds(), body.targetCourseId());
    }

    @PostMapping("/items/move-table")
    public MoveTableResponse moveTable(@RequestBody MoveTableRequest body) {
        requireBody(body);
        return floor.moveTable(body.orderItemIds(), body.targetTableId(), body.targetCheckId());
    }

    @PostMapping("/checks/{checkId}/split")
    public ChangeResult split(@PathVariable int checkId, @RequestBody SplitRequest body) {
        requireBody(body);
        return floor.split(checkId, body.orderItemIds());
    }

    @PostMapping("/checks/{checkId}/payments")
    public PaymentResponse pay(@PathVariable int checkId, @RequestBody PaymentRequest body) {
        return floor.pay(checkId, body);
    }

    private static void requireBody(Object body) {
        if (body == null) {
            throw ApiException.validationFailed("The request body is required.");
        }
    }
}
