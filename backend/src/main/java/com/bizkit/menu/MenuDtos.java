package com.bizkit.menu;

import com.bizkit.common.api.ApiShapes.AddOnChoiceResponse;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Response shapes for the menu endpoints (docs/api.md, MenuNode and the price endpoint). */
public final class MenuDtos {

    private MenuDtos() {
    }

    /**
     * MenuNode: one entry and its children, recursively. priceCents is null for
     * categories and defaultCourseId is null when an item has none.
     */
    public record MenuNodeResponse(
            int entryId,
            String name,
            String type,
            Integer priceCents,
            Integer defaultCourseId,
            @JsonProperty("isAvailable") boolean isAvailable,
            MenuNodeResponse[] children) {
    }

    /** GET /menu/items/{entryId}/price */
    public record PriceResponse(
            int entryId,
            String name,
            int basePriceCents,
            AddOnChoiceResponse[] addOns,
            int unitPriceCents) {
    }
}
