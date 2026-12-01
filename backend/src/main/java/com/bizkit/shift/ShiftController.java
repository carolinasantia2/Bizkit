package com.bizkit.shift;

import com.bizkit.common.model.SortTiming;
import com.bizkit.shift.ShiftDtos.ShiftReportResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// GET /shifts/{shiftId}/report and GET /shifts/{shiftId}/sort-timing.
// Paths are without /api; the context path will add it. All logic lives in ShiftService.
@RestController
public class ShiftController {

    private final ShiftService shift;

    public ShiftController(ShiftService shift) {
        this.shift = shift;
    }

    @GetMapping("/shifts/{shiftId}/report")
    public ShiftReportResponse report(
            @PathVariable int shiftId,
            @RequestParam(required = false) String sortBy,
            @RequestParam(required = false) String algorithm) {
        return shift.report(shiftId, sortBy, algorithm);
    }

    // sizes is a comma-separated int list,eg: "100,500".
    @GetMapping("/shifts/{shiftId}/sort-timing")
    public SortTiming[] sortTiming(
            @PathVariable int shiftId,
            @RequestParam(required = false) String sizes) {
        return shift.sortTiming(shiftId, sizes);
    }
}
