package com.bizkit.order;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bizkit.common.error.ApiExceptionHandler;
import com.bizkit.floor.FakeFloorRepository;
import com.bizkit.floor.FloorService;
import com.bizkit.menu.FakeMenuRepository;
import com.bizkit.menu.MenuService;
import com.bizkit.undo.UndoManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

// Controller tests: HTTP status codes and JSON field names, no live database.
class OrderControllerTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        FakeFloorRepository floorRepository = new FakeFloorRepository();
        UndoManager undo = new UndoManager();
        FloorService floor = new FloorService(floorRepository, undo);
        OrderService service = new OrderService(floor, floorRepository, new FakeOrderRepository(),
                new MenuService(new FakeMenuRepository()), undo);
        mvc = MockMvcBuilders
                .standaloneSetup(new OrderController(service))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void addItem_200WithChangeResult() throws Exception {
        mvc.perform(post("/checks/3/items")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"menuItemId\":40,\"addOnIds\":[41,42]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checks[0].checkId").value(3))
                .andExpect(jsonPath("$.checks[0].totalCents").value(6550))
                .andExpect(jsonPath("$.checks[0].courses[1].items[2].unitPriceCents").value(1550))
                .andExpect(jsonPath("$.removedCheckIds").isArray())
                .andExpect(jsonPath("$.undo.canUndo").value(true))
                .andExpect(jsonPath("$.undo.label").value("Added Classic Burger"))
                .andExpect(jsonPath("$.message").value("Added Classic Burger to Table 2"));
    }

    @Test
    void addItem_soldOut_409() throws Exception {
        mvc.perform(post("/checks/3/items")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"menuItemId\":72}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ITEM_UNAVAILABLE"));
    }

    @Test
    void removeItem_sent_409() throws Exception {
        mvc.perform(delete("/checks/3/items/7"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ITEM_ALREADY_SENT"));
    }

    @Test
    void removeItem_held_200() throws Exception {
        mvc.perform(delete("/checks/3/items/9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checks[0].totalCents").value(3150))
                .andExpect(jsonPath("$.undo.label").value("Removed Carbonara"));
    }

    @Test
    void send_200() throws Exception {
        mvc.perform(post("/checks/3/send")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"courseIds\":[2]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checks[0].courses[1].items[0].status").value("SENT"))
                .andExpect(jsonPath("$.message").value("Sent 2 items to the kitchen"));
    }

    @Test
    void openCheck_200_and_badBody_400() throws Exception {
        mvc.perform(post("/checks")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tableId\":1,\"serverId\":2,\"guestCount\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checks[0].checkLabel").value("Check 1"))
                .andExpect(jsonPath("$.message").value("Opened Check 1 on Table 1"));
        mvc.perform(post("/checks")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tableId\":1,\"serverId\":2,\"guestCount\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
    }
}
