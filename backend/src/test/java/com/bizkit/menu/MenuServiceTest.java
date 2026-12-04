package com.bizkit.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.adt.tree.LinkedMenuTree;
import com.bizkit.adt.tree.MenuNode;
import com.bizkit.common.error.ApiException;
import com.bizkit.common.error.ErrorCodes;
import com.bizkit.menu.MenuDtos.MenuNodeResponse;
import com.bizkit.menu.MenuDtos.PriceResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MenuServiceTest {

    private FakeMenuRepository repository;
    private MenuService service;

    @BeforeEach
    void setUp() {
        repository = new FakeMenuRepository();
        service = new MenuService(repository);
    }

    private static void error(int status, String code, Runnable call) {
        ApiException e = assertThrows(ApiException.class, call::run);
        assertEquals(status, e.getStatus().value());
        assertEquals(code, e.getCode());
    }

    // ---------- GET /menu ----------

    @Test
    void menuIsTheWholeTreeNested() {
        MenuNodeResponse root = service.getMenu();
        assertEquals("Menu", root.name());
        assertEquals("CATEGORY", root.type());
        assertEquals(2, root.children().length);
        MenuNodeResponse burgers = root.children()[0].children()[1];
        assertEquals("Burgers", burgers.name());
        MenuNodeResponse classic = burgers.children()[0];
        assertEquals("Classic Burger", classic.name());
        assertEquals(1200, (int) classic.priceCents());
        assertEquals(2, (int) classic.defaultCourseId());
        assertEquals(3, classic.children().length);
        assertEquals("ADD_ON", classic.children()[0].type());
    }

    @Test
    void categoriesHaveNullPriceAndDrinksHaveNullCourse() {
        MenuNodeResponse root = service.getMenu();
        assertNull(root.priceCents());
        MenuNodeResponse soda = root.children()[1].children()[0].children()[0];
        assertEquals("Soda", soda.name());
        assertNull(soda.defaultCourseId());
    }

    @Test
    void soldOutItemIsIncludedButUnavailable() {
        MenuNodeResponse desserts = service.getMenu().children()[0].children()[3];
        MenuNodeResponse tiramisu = desserts.children()[1];
        assertEquals("Tiramisu", tiramisu.name());
        assertFalse(tiramisu.isAvailable());
        assertTrue(desserts.children()[0].isAvailable());
    }

    @Test
    void menuIsLoadedOnceAndKept() {
        service.getMenu();
        service.getMenu();
        service.tree();
        assertEquals(1, repository.loads);
    }

    // ---------- GET /menu/items/{entryId}/price ----------

    @Test
    void priceIncludesChosenAddOns() {
        PriceResponse price = service.price(40, new int[] { 41, 42 });
        assertEquals("Classic Burger", price.name());
        assertEquals(1200, price.basePriceCents());
        assertEquals(1550, price.unitPriceCents());
        assertEquals(2, price.addOns().length);
        assertEquals("Cheese", price.addOns()[0].name());
        assertEquals(150, price.addOns()[0].priceCents());
    }

    @Test
    void repeatedAddOnCountsOnce() {
        PriceResponse price = service.price(40, new int[] { 41, 41 });
        assertEquals(1350, price.unitPriceCents());
        assertEquals(1, price.addOns().length);
    }

    @Test
    void noAddOnsIsTheBasePrice() {
        assertEquals(1200, service.price(40, null).unitPriceCents());
        assertEquals(1200, service.price(40, new int[0]).unitPriceCents());
    }

    @Test
    void missingEntryIs404() {
        error(404, ErrorCodes.MENU_ENTRY_NOT_FOUND, () -> service.price(999, new int[0]));
        error(404, ErrorCodes.MENU_ENTRY_NOT_FOUND, () -> service.price(40, new int[] { 999 }));
    }

    @Test
    void categoryOrAddOnFromAnotherItemIs400() {
        error(400, ErrorCodes.VALIDATION_FAILED, () -> service.price(11, new int[0]));
        error(400, ErrorCodes.VALIDATION_FAILED, () -> service.price(40, new int[] { 45 }));
    }

    // ---------- parseIds ----------

    @Test
    void parseIdsReadsCommaSeparatedIds() {
        int[] ids = MenuService.parseIds(" 41, 42 ", "addOnIds");
        assertEquals(2, ids.length);
        assertEquals(41, ids[0]);
        assertEquals(42, ids[1]);
        assertEquals(0, MenuService.parseIds(null, "addOnIds").length);
        assertEquals(0, MenuService.parseIds("  ", "addOnIds").length);
    }

    @Test
    void parseIdsRejectsNonNumbers() {
        error(400, ErrorCodes.VALIDATION_FAILED, () -> MenuService.parseIds("41,abc", "addOnIds"));
    }

    // ---------- building the tree from rows in any order ----------

    @Test
    void buildTreeAcceptsRowsInAnyOrder() {
        ListInterface<JdbcMenuRepository.MenuRow> rows = new ArrayBasedList<>();
        // Children listed before their parents, as a query without ORDER BY may return them.
        rows.add(new JdbcMenuRepository.MenuRow(40, MenuNode.addOn(41, "Cheese", 1, 150)));
        rows.add(new JdbcMenuRepository.MenuRow(11, MenuNode.item(40, "Classic Burger", 1, 1200, 2, true)));
        rows.add(new JdbcMenuRepository.MenuRow(1, MenuNode.category(11, "Burgers", 2)));
        rows.add(new JdbcMenuRepository.MenuRow(1, MenuNode.category(10, "Starters", 1)));
        rows.add(new JdbcMenuRepository.MenuRow(0, MenuNode.category(1, "Menu", 1)));

        LinkedMenuTree tree = JdbcMenuRepository.buildTree(rows);

        assertEquals(5, tree.size());
        assertEquals(4, tree.height());
        assertEquals("Starters", tree.getRoot().getChildren().get(0).getName());
        assertEquals(1350, tree.priceWithAddOns(40, new int[] { 41 }));
    }

    @Test
    void buildTreeRejectsOrphansAndMissingRoot() {
        ListInterface<JdbcMenuRepository.MenuRow> orphan = new ArrayBasedList<>();
        orphan.add(new JdbcMenuRepository.MenuRow(0, MenuNode.category(1, "Menu", 1)));
        orphan.add(new JdbcMenuRepository.MenuRow(99, MenuNode.category(2, "Lost", 1)));
        assertThrows(IllegalStateException.class, () -> JdbcMenuRepository.buildTree(orphan));

        ListInterface<JdbcMenuRepository.MenuRow> noRoot = new ArrayBasedList<>();
        noRoot.add(new JdbcMenuRepository.MenuRow(1, MenuNode.category(2, "Food", 1)));
        assertThrows(IllegalStateException.class, () -> JdbcMenuRepository.buildTree(noRoot));
    }
}
