package com.bizkit.undo;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bizkit.common.error.ApiExceptionHandler;
import com.bizkit.floor.FakeFloorRepository;
import com.bizkit.floor.FloorDtos;
import com.bizkit.floor.FloorService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

// Controller tests: HTTP status codes and JSON field shapes, no live database.
// Uses standaloneSetup with real UndoService, FloorUndoTarget, FloorService
// and FakeFloorRepository.
class UndoControllerTest {

    private MockMvc mvc;
    private UndoManager undoManager;
    private FloorService floor;

    @BeforeEach
    void setUp() {
        undoManager = new UndoManager();
        // 2-arg constructor is public; FloorService.now() uses max(now, openedAt).
        floor = new FloorService(new FakeFloorRepository(), undoManager);
        FloorUndoTarget floorTarget = new FloorUndoTarget(floor);
        UndoService service = new UndoService(undoManager, floorTarget);
        mvc = MockMvcBuilders
                .standaloneSetup(new UndoController(service))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    // ---- GET /undo ----

    @Test
    void get_emptyStack_200WithUndoStateFields() throws Exception {
        mvc.perform(get("/undo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canUndo").value(false))
                .andExpect(jsonPath("$.label").isEmpty())
                .andExpect(jsonPath("$.blocked").value(false))
                .andExpect(jsonPath("$.blockedReason").isEmpty());
    }

    @Test
    void get_entryOnStack_200WithLabelAndCanUndoTrue() throws Exception {
        // A real move puts items in the correct position so not blocked.
        floor.moveCourse(3, new int[]{8, 9}, 1);

        mvc.perform(get("/undo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canUndo").value(true))
                .andExpect(jsonPath("$.label").value("Moved 2 items to Apps"))
                .andExpect(jsonPath("$.blocked").value(false))
                .andExpect(jsonPath("$.blockedReason").isEmpty());
    }

    @Test
    void get_blockedByPayment_200WithBlockedTrueAndReason() throws Exception {
        // Load the floor, push an entry that touches check 3, add a partial payment.
        floor.getTables();
        undoManager.push(UndoAction.moveCourse("Moved 1 item to Apps",
                new ItemMove[]{ItemMove.moved(8, 3, 2, 0, 3, 1, null)}));
        floor.pay(3, new FloorDtos.PaymentRequest("CASH", 1000, 0, null, null, 2000));

        mvc.perform(get("/undo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canUndo").value(false))
                .andExpect(jsonPath("$.blocked").value(true))
                .andExpect(jsonPath("$.blockedReason").value("Can't undo: Table 2 has a payment"));
    }

    // ---- POST /undo ----

    @Test
    void post_emptyStack_409NothingToUndo() throws Exception {
        mvc.perform(post("/undo"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("NOTHING_TO_UNDO"));
    }

    @Test
    void post_successfulUndo_200WithChangeResultFields() throws Exception {
        // A real move gives us an undoable entry.
        floor.moveCourse(3, new int[]{8, 9}, 1);

        mvc.perform(post("/undo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checks").isArray())
                .andExpect(jsonPath("$.removedCheckIds").isArray())
                .andExpect(jsonPath("$.undo.canUndo").isBoolean())
                .andExpect(jsonPath("$.undo.blocked").value(false))
                .andExpect(jsonPath("$.message").value("Undid: Moved 2 items to Apps"));
    }

    @Test
    void post_blockedByPayment_409CheckHasPayment() throws Exception {
        floor.getTables();
        undoManager.push(UndoAction.moveCourse("Moved 1 item to Apps",
                new ItemMove[]{ItemMove.moved(8, 3, 2, 0, 3, 1, null)}));
        floor.pay(3, new FloorDtos.PaymentRequest("CASH", 1000, 0, null, null, 2000));

        mvc.perform(post("/undo"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CHECK_HAS_PAYMENT"));
    }

    // ---- POST /undo/skip ----

    @Test
    void postSkip_emptyStack_409NothingToUndo() throws Exception {
        mvc.perform(post("/undo/skip"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("NOTHING_TO_UNDO"));
    }

    @Test
    void postSkip_unblockedEntry_409UndoNotPossible() throws Exception {
        // A real move is not blocked (items are where the entry says they are).
        floor.moveCourse(3, new int[]{8, 9}, 1);

        mvc.perform(post("/undo/skip"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("UNDO_NOT_POSSIBLE"));
    }

    @Test
    void postSkip_blockedEntry_200WithNewUndoState() throws Exception {
        // The stale entry says items are in course 1, but they're in course 2.
        floor.getTables();
        undoManager.push(UndoAction.moveCourse("Moved 2 items to Apps",
                new ItemMove[]{
                    ItemMove.moved(8, 3, 2, 0, 3, 1, null),
                    ItemMove.moved(9, 3, 2, 1, 3, 1, null)
                }));

        mvc.perform(post("/undo/skip"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canUndo").value(false))
                .andExpect(jsonPath("$.blocked").value(false));
    }
}
