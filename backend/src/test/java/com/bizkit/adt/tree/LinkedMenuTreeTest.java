package com.bizkit.adt.tree;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.CategoryTotal;
import com.bizkit.common.model.ReportRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests for the MenuTree ADT, using the demo menu from
 * database/scripts/post-deployment/menu_data.sql (same IDs, names, prices
 * and display order).
 */
class LinkedMenuTreeTest {

	private LinkedMenuTree menu;

	/** Builds the 32-entry demo menu, parents first, as MenuRepository will. */
	@BeforeEach
	void buildDemoMenu() {
		menu = new LinkedMenuTree(MenuNode.category(1, "Menu", 1));
		menu.addChild(1, MenuNode.category(2, "Food", 1));
		menu.addChild(1, MenuNode.category(3, "Drinks", 2));

		menu.addChild(2, MenuNode.category(10, "Starters", 1));
		menu.addChild(2, MenuNode.category(11, "Burgers", 2));
		menu.addChild(2, MenuNode.category(12, "Mains", 3));
		menu.addChild(2, MenuNode.category(13, "Desserts", 4));
		menu.addChild(2, MenuNode.category(15, "Brunch specials", 5));
		menu.addChild(3, MenuNode.category(14, "Soft drinks", 1));

		menu.addChild(10, MenuNode.item(20, "Fries", 1, 500, 1, true));
		menu.addChild(10, MenuNode.item(21, "Caesar salad", 2, 1200, 1, true));
		menu.addChild(10, MenuNode.item(22, "Wings", 3, 900, 1, true));
		menu.addChild(11, MenuNode.item(40, "Classic Burger", 1, 1200, 2, true));
		menu.addChild(11, MenuNode.item(44, "Veggie Burger", 2, 1300, 2, true));
		menu.addChild(12, MenuNode.item(30, "Chicken parm", 1, 1950, 2, true));
		menu.addChild(12, MenuNode.item(31, "Carbonara", 2, 1850, 2, true));
		menu.addChild(12, MenuNode.item(32, "Salmon", 3, 1900, 2, true));
		menu.addChild(13, MenuNode.item(70, "Brownie", 1, 700, 3, true));
		menu.addChild(13, MenuNode.item(72, "Tiramisu", 2, 800, 3, false));
		menu.addChild(15, MenuNode.item(80, "Avocado toast", 1, 1100, 1, true));
		menu.addChild(14, MenuNode.item(50, "Soda", 1, 300, MenuNode.NO_COURSE, true));
		menu.addChild(14, MenuNode.item(51, "Lemonade", 2, 400, MenuNode.NO_COURSE, true));

		menu.addChild(20, MenuNode.addOn(60, "Truffle oil", 1, 200));
		menu.addChild(21, MenuNode.addOn(61, "Add chicken", 1, 500));
		menu.addChild(22, MenuNode.addOn(62, "Extra hot", 1, 0));
		menu.addChild(22, MenuNode.addOn(63, "Blue cheese dip", 2, 100));
		menu.addChild(40, MenuNode.addOn(41, "Cheese", 1, 150));
		menu.addChild(40, MenuNode.addOn(42, "Bacon", 2, 200));
		menu.addChild(40, MenuNode.addOn(43, "Avocado", 3, 250));
		menu.addChild(44, MenuNode.addOn(45, "Cheese", 1, 150));
		menu.addChild(32, MenuNode.addOn(64, "Side salad", 1, 400));
		menu.addChild(70, MenuNode.addOn(71, "Ice cream", 1, 200));
	}

	// ---------- shape of the demo menu ----------

	@Test
	void demoMenuHasExpectedShape() {
		assertEquals("Menu", menu.getRoot().getName());
		assertEquals(32, menu.size());
		assertEquals(13, menu.countItems());
		assertEquals(5, menu.height()); // Menu > Food > Burgers > Classic Burger > Cheese
	}

	@Test
	void rootAloneHasHeightOneAndNoItems() {
		LinkedMenuTree empty = new LinkedMenuTree(MenuNode.category(1, "Menu", 1));
		assertEquals(1, empty.size());
		assertEquals(1, empty.height());
		assertEquals(0, empty.countItems());
		assertTrue(empty.getRoot().isLeaf());
	}

	@Test
	void rootMustBeACategory() {
		assertThrows(IllegalArgumentException.class, () -> new LinkedMenuTree(MenuNode.item(1, "Soda", 1, 300, 1, true)));
		assertThrows(IllegalArgumentException.class, () -> new LinkedMenuTree(null));
	}

	// ---------- findById ----------

	@Test
	void findByIdFindsRootAndDeepEntries() {
		assertEquals("Menu", menu.findById(1).getName());
		MenuNode avocado = menu.findById(43);
		assertNotNull(avocado);
		assertEquals("Avocado", avocado.getName());
		assertEquals(EntryType.ADD_ON, avocado.getType());
	}

	@Test
	void findByIdReturnsNullForMissingId() {
		assertNull(menu.findById(999));
	}

	// ---------- findByName ----------

	@Test
	void findByNameIgnoresCaseAndSpaces() {
		assertEquals(40, menu.findByName("classic burger").getEntryId());
		assertEquals(40, menu.findByName("  CLASSIC BURGER ").getEntryId());
	}

	@Test
	void findByNameReturnsFirstMatchInDisplayOrder() {
		// "Cheese" is under both burgers; the Classic Burger comes first.
		assertEquals(41, menu.findByName("Cheese").getEntryId());
	}

	@Test
	void findByNameReturnsNullWhenMissingOrBlank() {
		assertNull(menu.findByName("Pizza"));
		assertNull(menu.findByName(""));
		assertNull(menu.findByName(null));
	}

	// ---------- addChild ----------

	@Test
	void addChildKeepsSiblingsInDisplayOrder() {
		LinkedMenuTree tree = new LinkedMenuTree(MenuNode.category(1, "Menu", 1));
		tree.addChild(1, MenuNode.category(4, "Third", 3));
		tree.addChild(1, MenuNode.category(2, "First", 1));
		tree.addChild(1, MenuNode.category(3, "Second", 2));

		ListInterface<MenuNode> children = tree.getRoot().getChildren();
		assertEquals("First", children.get(0).getName());
		assertEquals("Second", children.get(1).getName());
		assertEquals("Third", children.get(2).getName());
	}

	@Test
	void addChildRejectsTypesThatCantGoUnderTheParent() {
		// An add-on under a category, and an item under an add-on.
		assertThrows(IllegalArgumentException.class, () -> menu.addChild(11, MenuNode.addOn(90, "Pickles", 9, 50)));
		assertThrows(IllegalArgumentException.class, () -> menu.addChild(41, MenuNode.item(91, "Fries", 9, 500, 1, true)));
		// A category under an item.
		assertThrows(IllegalArgumentException.class, () -> menu.addChild(40, MenuNode.category(92, "Sides", 9)));
	}

	@Test
	void addChildRejectsMissingParentDuplicateIdAndNull() {
		assertThrows(IllegalArgumentException.class, () -> menu.addChild(999, MenuNode.category(90, "Kids", 9)));
		assertThrows(IllegalArgumentException.class, () -> menu.addChild(11, MenuNode.item(40, "Another burger", 9, 1000, 2, true)));
		assertThrows(IllegalArgumentException.class, () -> menu.addChild(11, null));
	}

	// ---------- priceWithAddOns ----------

	@Test
	void priceIncludesChosenAddOns() {
		// Classic Burger with Cheese and Bacon: 1200 + 150 + 200.
		assertEquals(1550, menu.priceWithAddOns(40, new int[] { 41, 42 }));
	}

	@Test
	void priceWithoutAddOnsIsTheBasePrice() {
		assertEquals(1200, menu.priceWithAddOns(40, new int[0]));
		assertEquals(1200, menu.priceWithAddOns(40, null));
	}

	@Test
	void priceCountsARepeatedAddOnOnce() {
		assertEquals(1350, menu.priceWithAddOns(40, new int[] { 41, 41 }));
	}

	@Test
	void freeAddOnAddsNothing() {
		assertEquals(900, menu.priceWithAddOns(22, new int[] { 62 }));
	}

	@Test
	void priceRejectsAddOnsFromAnotherItem() {
		// 45 is the Veggie Burger's cheese, not the Classic Burger's.
		assertThrows(IllegalArgumentException.class, () -> menu.priceWithAddOns(40, new int[] { 45 }));
	}

	@Test
	void priceRejectsEntriesThatArentItemsOrDontExist() {
		assertThrows(IllegalArgumentException.class, () -> menu.priceWithAddOns(11, new int[0])); // a category
		assertThrows(IllegalArgumentException.class, () -> menu.priceWithAddOns(41, new int[0])); // an add-on
		assertThrows(IllegalArgumentException.class, () -> menu.priceWithAddOns(999, new int[0]));
	}

	// ---------- categoryTotals ----------

	@Test
	void categoryTotalsFollowDisplayOrderAndSkipZeroCategories() {
		ListInterface<ReportRow> rows = new ArrayBasedList<>();
		rows.add(ReportRow.unranked(50, "Soda", 2, 600));
		rows.add(ReportRow.unranked(32, "Salmon", 1, 1900));
		rows.add(ReportRow.unranked(40, "Classic Burger", 1, 1400));
		rows.add(ReportRow.unranked(22, "Wings", 1, 900));

		ListInterface<CategoryTotal> totals = menu.categoryTotals(rows);

		assertEquals(4, totals.size());
		assertEquals(new CategoryTotal(10, "Starters", 900), totals.get(0));
		assertEquals(new CategoryTotal(11, "Burgers", 1400), totals.get(1));
		assertEquals(new CategoryTotal(12, "Mains", 1900), totals.get(2));
		assertEquals(new CategoryTotal(14, "Soft drinks", 600), totals.get(3));
	}

	@Test
	void categoryTotalsAddItemsInTheSameCategory() {
		ListInterface<ReportRow> rows = new ArrayBasedList<>();
		rows.add(ReportRow.unranked(30, "Chicken parm", 1, 1950));
		rows.add(ReportRow.unranked(31, "Carbonara", 2, 3700));

		ListInterface<CategoryTotal> totals = menu.categoryTotals(rows);

		assertEquals(1, totals.size());
		assertEquals(new CategoryTotal(12, "Mains", 5650), totals.get(0));
	}

	@Test
	void categoryTotalIncludesSubCategoriesAndComesBeforeThem() {
		// A group that holds items and a sub-group: the parent total includes the
		// sub-group's sales, and the parent is listed first.
		LinkedMenuTree tree = new LinkedMenuTree(MenuNode.category(1, "Menu", 1));
		tree.addChild(1, MenuNode.category(2, "Drinks", 1));
		tree.addChild(2, MenuNode.item(3, "Soda", 1, 300, MenuNode.NO_COURSE, true));
		tree.addChild(2, MenuNode.category(4, "Cocktails", 2));
		tree.addChild(4, MenuNode.item(5, "Mojito", 1, 1000, MenuNode.NO_COURSE, true));

		ListInterface<ReportRow> rows = new ArrayBasedList<>();
		rows.add(ReportRow.unranked(3, "Soda", 1, 300));
		rows.add(ReportRow.unranked(5, "Mojito", 1, 1000));

		ListInterface<CategoryTotal> totals = tree.categoryTotals(rows);

		assertEquals(2, totals.size());
		assertEquals(new CategoryTotal(2, "Drinks", 1300), totals.get(0));
		assertEquals(new CategoryTotal(4, "Cocktails", 1000), totals.get(1));
	}

	@Test
	void categoryTotalsAreEmptyWithNoSales() {
		assertTrue(menu.categoryTotals(new ArrayBasedList<>()).isEmpty());
	}

	@Test
	void categoryTotalsRejectNullRows() {
		assertThrows(IllegalArgumentException.class, () -> menu.categoryTotals(null));
	}

	// ---------- MenuNode and EntryType ----------

	@Test
	void entryTypeCodesMatchTheDatabase() {
		assertEquals(EntryType.CATEGORY, EntryType.fromCode('C'));
		assertEquals(EntryType.ITEM, EntryType.fromCode('I'));
		assertEquals(EntryType.ADD_ON, EntryType.fromCode('A'));
		assertEquals('I', EntryType.ITEM.getCode());
		assertThrows(IllegalArgumentException.class, () -> EntryType.fromCode('X'));
	}

	@Test
	void soldOutItemIsMarkedUnavailable() {
		assertFalse(menu.findById(72).isAvailable()); // Tiramisu
		assertTrue(menu.findById(70).isAvailable());
	}

	@Test
	void nodesRejectInvalidValues() {
		assertThrows(IllegalArgumentException.class, () -> MenuNode.category(0, "Menu", 1));
		assertThrows(IllegalArgumentException.class, () -> MenuNode.category(1, " ", 1));
		assertThrows(IllegalArgumentException.class, () -> MenuNode.category(1, "Menu", 0));
		assertThrows(IllegalArgumentException.class, () -> MenuNode.item(1, "Soda", 1, -100, 1, true));
		assertThrows(IllegalArgumentException.class, () -> MenuNode.item(1, "Soda", 1, 300, 0, true));
	}

	@Test
	void toStringShowsTheTreeIndentedByLevel() {
		String text = menu.toString();
		assertTrue(text.startsWith("Menu (category)\n  Food (category)\n    Starters (category)\n"));
		assertTrue(text.contains("\n      Classic Burger (item, $12.00)\n        Cheese (add-on, $1.50)\n"));
		assertTrue(text.contains("Tiramisu (item, $8.00, sold out)"));
	}
}