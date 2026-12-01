package com.bizkit.undo;

import com.bizkit.common.api.ApiShapes.ChangeResult;
import com.bizkit.common.api.ApiShapes.UndoState;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

// The three undo endpoints (docs/api.md). Paths are written without /api,
// which the context path adds. All the logic is in UndoService.
@RestController
public class UndoController {

    private final UndoService undoService;

    public UndoController(UndoService undoService) {
        this.undoService = undoService;
    }

    @GetMapping("/undo")
    public UndoState state() {
        return undoService.state();
    }

    @PostMapping("/undo")
    public ChangeResult undo() {
        return undoService.undo();
    }

    @PostMapping("/undo/skip")
    public UndoState skip() {
        return undoService.skip();
    }
}
