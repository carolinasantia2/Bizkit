package com.bizkit.menu;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bizkit.common.error.ApiExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

// Controller tests: HTTP status codes and JSON field names, no live database.
class MenuControllerTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders
                .standaloneSetup(new MenuController(new MenuService(new FakeMenuRepository())))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void menu_200WithTheMenuNodeFields() throws Exception {
        mvc.perform(get("/menu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entryId").value(1))
                .andExpect(jsonPath("$.name").value("Menu"))
                .andExpect(jsonPath("$.type").value("CATEGORY"))
                .andExpect(jsonPath("$.priceCents").isEmpty())
                .andExpect(jsonPath("$.isAvailable").value(true))      // the api.md name, not "available"
                .andExpect(jsonPath("$.children[0].children[1].children[0].name").value("Classic Burger"))
                .andExpect(jsonPath("$.children[0].children[1].children[0].priceCents").value(1200))
                .andExpect(jsonPath("$.children[0].children[3].children[1].isAvailable").value(false)); // Tiramisu
    }

    @Test
    void price_200WithAddOns() throws Exception {
        mvc.perform(get("/menu/items/40/price?addOnIds=41,42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.basePriceCents").value(1200))
                .andExpect(jsonPath("$.unitPriceCents").value(1550))
                .andExpect(jsonPath("$.addOns.length()").value(2))
                .andExpect(jsonPath("$.addOns[1].name").value("Bacon"));
    }

    @Test
    void price_badAddOnList_400() throws Exception {
        mvc.perform(get("/menu/items/40/price?addOnIds=41,abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
    }

    @Test
    void price_missingEntry_404() throws Exception {
        mvc.perform(get("/menu/items/999/price"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("MENU_ENTRY_NOT_FOUND"));
    }
}
