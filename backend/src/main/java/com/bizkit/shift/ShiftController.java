package com.bizkit.shift;

import com.bizkit.common.model.SortTiming;
import com.bizkit.shift.ShiftDtos.ShiftCloseRequest;
import com.bizkit.shift.ShiftDtos.ShiftCloseResponse;
import com.bizkit.shift.ShiftDtos.ShiftReportResponse;
import com.bizkit.shift.ShiftDtos.ShiftSummaryResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// GET /shifts/current/summary, POST /shifts/current/close,
// GET /shifts/{shiftId}/report, GET /shifts/{shiftId}/sort-timing.
// Paths are without /api; the context path will add it. All logic lives in ShiftService.
@RestController
public class ShiftController {

    private final ShiftService shift;

    public ShiftController(ShiftService shift) {
        this.shift = shift;
    }

    @GetMapping("/shifts/current/summary")
    public ShiftSummaryResponse summary() {
        return shift.summary();
    }

    @PostMapping("/shifts/current/close")
    public ShiftCloseResponse close(@RequestBody ShiftCloseRequest request) {
        return shift.close(request);
    }

    @GetMapping("/shifts/{shiftId}/report")
    public ShiftReportResponse report(
            @PathVariable int shiftId,
            @RequestParam(required = false) String sortBy,
            @RequestParam(required = false) String algorithm) {
        return shift.report(shiftId, sortBy, algorithm);
    }

    // sizes is a comma-separated int list, e.g. "100,500".
    @GetMapping("/shifts/{shiftId}/sort-timing")
    public SortTiming[] sortTiming(
            @PathVariable int shiftId,
            @RequestParam(required = false) String sizes) {
        return shift.sortTiming(shiftId, sizes);
    }
}
