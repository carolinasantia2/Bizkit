package com.bizkit.menu;

import com.bizkit.menu.MenuDtos.MenuNodeResponse;
import com.bizkit.menu.MenuDtos.PriceResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// GET /menu and GET /menu/items/{entryId}/price. Paths are written without /api,
// which the context path adds. All the logic is in MenuService.
@RestController
public class MenuController {

    private final MenuService menu;

    public MenuController(MenuService menu) {
        this.menu = menu;
    }

    @GetMapping("/menu")
    public MenuNodeResponse menu() {
        return menu.getMenu();
    }

    // addOnIds is a comma-separated list, e.g. ?addOnIds=41,42
    @GetMapping("/menu/items/{entryId}/price")
    public PriceResponse price(@PathVariable int entryId, @RequestParam(required = false) String addOnIds) {
        return menu.price(entryId, MenuService.parseIds(addOnIds, "addOnIds"));
    }
}
