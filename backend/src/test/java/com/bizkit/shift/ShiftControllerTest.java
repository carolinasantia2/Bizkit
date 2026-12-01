package com.bizkit.shift;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.common.error.ApiExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

// Controller tests HTTP status codes and JSON field names,no live database.
// Uses standaloneSetup with a real ShiftService.

class ShiftControllerTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        ShiftService service = new ShiftService(
                new FakeShiftRepository(),
                rows -> new ArrayBasedList<>());
        mvc = MockMvcBuilders
                .standaloneSetup(new ShiftController(service))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    // ---- report ----

    @Test
    void report_unknownShift_404() throws Exception {
        mvc.perform(get("/shifts/999/report"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SHIFT_NOT_FOUND"));
    }

    @Test
    void report_badSortBy_400() throws Exception {
        mvc.perform(get("/shifts/1/report?sortBy=invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
    }

    @Test
    void report_badAlgorithm_400() throws Exception {
        mvc.perform(get("/shifts/1/report?algorithm=quicksort"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
    }

    @Test
    void report_validRequest_200WithExpectedFields() throws Exception {
        mvc.perform(get("/shifts/1/report"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shiftId").value(1))
                .andExpect(jsonPath("$.shiftName").value("Brunch"))
                .andExpect(jsonPath("$.sortBy").value("quantity"))
                .andExpect(jsonPath("$.algorithm").value("merge"))
                .andExpect(jsonPath("$.paidCheckCount").value(2))
                .andExpect(jsonPath("$.paidTotalCents").value(4700))
                .andExpect(jsonPath("$.rows").isArray())
                .andExpect(jsonPath("$.rows[0].rank").value(1))
                .andExpect(jsonPath("$.rows[0].menuItemId").isNumber())
                .andExpect(jsonPath("$.rows[0].quantity").isNumber())
                .andExpect(jsonPath("$.rows[0].revenueCents").isNumber())
                .andExpect(jsonPath("$.categoryTotals").isArray());
    }

    @Test
    void report_sortByRevenue_200() throws Exception {
        mvc.perform(get("/shifts/1/report?sortBy=revenue&algorithm=insertion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sortBy").value("revenue"))
                .andExpect(jsonPath("$.algorithm").value("insertion"))
                .andExpect(jsonPath("$.rows[0].revenueCents").value(3000));   // Burger first
    }

    // ---- sort-timing ----

    @Test
    void sortTiming_unknownShift_404() throws Exception {
        mvc.perform(get("/shifts/999/sort-timing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SHIFT_NOT_FOUND"));
    }

    @Test
    void sortTiming_zeroSize_400() throws Exception {
        mvc.perform(get("/shifts/1/sort-timing?sizes=0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
    }

    @Test
    void sortTiming_oversizedEntry_400() throws Exception {
        mvc.perform(get("/shifts/1/sort-timing?sizes=20001"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
    }

    @Test
    void sortTiming_validRequest_200WithArray() throws Exception {
        mvc.perform(get("/shifts/1/sort-timing?sizes=100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].algorithm").isString())
                .andExpect(jsonPath("$[0].itemCount").isNumber())
                .andExpect(jsonPath("$[0].elapsedMicros").isNumber());
    }
}
