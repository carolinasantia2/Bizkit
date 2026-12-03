package com.bizkit.adt.tree;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.CategoryTotal;
import com.bizkit.common.model.ReportRow;

/**
 * MenuTreeInterface as a linked general tree: the data structure (how the
 * tree keeps its promises).
 *
 * Each MenuNode links to its children through a ListInterface (the team's
 * ArrayBasedList), kept in displayOrder. There is no index by ID, so lookups
 * walk the tree.
 *
 * Running times, for n entries in the tree, c children of one node, k entries
 * under one item, and r report rows:
 * - findById, findByName: O(n), may visit every node
 * - addChild: O(n + c), find the parent, then an ordered insert
 * - priceWithAddOns: O(n + k * a), find the item, check a chosen add-ons, walk its subtree
 * - countItems, size, height: O(n), visit every node once
 * - categoryTotals: O(n * r), one linear search of the rows per item
 * - recursion depth: the tree's height (5 for the demo menu)
 */
public class LinkedMenuTree implements MenuTreeInterface {

	private final MenuNode root;

	/** Creates a tree with the given root, which must be a category with no children yet. */
	public LinkedMenuTree(MenuNode root) {
		if (root == null) {
			throw new IllegalArgumentException("root is required.");
		}
		if (root.getType() != EntryType.CATEGORY) {
			throw new IllegalArgumentException("The root must be a category, was " + root.getType());
		}
		if (!root.isLeaf()) {
			throw new IllegalArgumentException("Create the root without children, then add them with addChild.");
		}
		this.root = root;
	}

	@Override
	public MenuNode getRoot() {
		return root;
	}

	// ---------- adding ----------

	@Override
	public void addChild(int parentEntryId, MenuNode child) {
		if (child == null) {
			throw new IllegalArgumentException("child is required.");
		}
		if (!child.isLeaf()) {
			throw new IllegalArgumentException("Add " + child.getName() + " before its own children.");
		}
		MenuNode parent = findById(parentEntryId);
		if (parent == null) {
			throw new IllegalArgumentException("No menu entry " + parentEntryId + " to add " + child.getName() + " under.");
		}
		if (!parent.getType().canHold(child.getType())) {
			throw new IllegalArgumentException(
					"A " + child.getType() + " can't go under a " + parent.getType() + " (" + parent.getName() + ").");
		}
		if (findById(child.getEntryId()) != null) {
			throw new IllegalArgumentException("Menu entry " + child.getEntryId() + " is already in the tree.");
		}

		// Ordered insert: the new child goes after every sibling with the same or
		// a smaller displayOrder, so siblings stay sorted and ties keep their order.
		ListInterface<MenuNode> siblings = parent.getChildren();
		int position = siblings.size();
		for (int i = 0; i < siblings.size(); i++) {
			if (siblings.get(i).getDisplayOrder() > child.getDisplayOrder()) {
				position = i;
				break;
			}
		}
		siblings.add(position, child);
	}

	// ---------- searching ----------

	@Override
	public MenuNode findById(int entryId) {
		return findById(root, entryId);
	}

	/** Pre-order search: this node, then each child's subtree in display order. */
	private MenuNode findById(MenuNode node, int entryId) {
		if (node.getEntryId() == entryId) {
			return node; // base case: found
		}
		for (MenuNode child : node.getChildren()) {
			MenuNode found = findById(child, entryId); // recursive case: search the subtree
			if (found != null) {
				return found;
			}
		}
		return null; // base case: not in this subtree
	}

	@Override
	public MenuNode findByName(String name) {
		if (name == null || name.isBlank()) {
			return null;
		}
		return findByName(root, name.trim());
	}

	private MenuNode findByName(MenuNode node, String name) {
		if (node.getName().equalsIgnoreCase(name)) {
			return node;
		}
		for (MenuNode child : node.getChildren()) {
			MenuNode found = findByName(child, name);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	// ---------- pricing ----------

	@Override
	public int priceWithAddOns(int itemEntryId, int[] addOnIds) {
		MenuNode item = findById(itemEntryId);
		if (item == null) {
			throw new IllegalArgumentException("No menu entry " + itemEntryId + ".");
		}
		if (item.getType() != EntryType.ITEM) {
			throw new IllegalArgumentException(item.getName() + " is a " + item.getType() + ", not an item.");
		}
		int[] chosen = addOnIds == null ? new int[0] : addOnIds;
		for (int addOnId : chosen) {
			MenuNode addOn = findById(item, addOnId);
			if (addOn == null || addOn.getType() != EntryType.ADD_ON) {
				throw new IllegalArgumentException("Entry " + addOnId + " isn't an add-on of " + item.getName() + ".");
			}
		}
		// The item's own price always counts; its add-ons count only if chosen.
		return item.getPriceCents() + chosenAddOnTotal(item, chosen);
	}

	/**
	 * The price of every chosen entry below this node. Each node is visited
	 * once, so an ID listed twice is still counted once.
	 */
	private int chosenAddOnTotal(MenuNode node, int[] chosen) {
		int total = 0;
		for (MenuNode child : node.getChildren()) {
			if (isListed(child.getEntryId(), chosen)) {
				total += child.getPriceCents();
			}
			total += chosenAddOnTotal(child, chosen); // add-ons of add-ons, if any
		}
		return total;
	}

	private static boolean isListed(int entryId, int[] ids) {
		for (int id : ids) {
			if (id == entryId) {
				return true;
			}
		}
		return false;
	}

	// ---------- counting ----------

	@Override
	public int countItems() {
		return countItems(root);
	}

	private int countItems(MenuNode node) {
		int count = node.getType() == EntryType.ITEM ? 1 : 0; // this node
		for (MenuNode child : node.getChildren()) {
			count += countItems(child); // plus every subtree
		}
		return count;
	}

	@Override
	public int size() {
		return size(root);
	}

	private int size(MenuNode node) {
		int count = 1;
		for (MenuNode child : node.getChildren()) {
			count += size(child);
		}
		return count;
	}

	@Override
	public int height() {
		return height(root);
	}

	private int height(MenuNode node) {
		int tallestChild = 0;
		for (MenuNode child : node.getChildren()) {
			int childHeight = height(child);
			if (childHeight > tallestChild) {
				tallestChild = childHeight;
			}
		}
		return 1 + tallestChild; // a leaf is 1 level
	}

	// ---------- shift report ----------

	@Override
	public ListInterface<CategoryTotal> categoryTotals(ListInterface<ReportRow> rows) {
		if (rows == null) {
			throw new IllegalArgumentException("rows is required (pass an empty list for no sales).");
		}
		ListInterface<CategoryTotal> totals = new ArrayBasedList<>();
		categoryRevenue(root, rows, totals);
		return totals;
	}

	/**
	 * Returns the revenue of this category's subtree, and adds a CategoryTotal
	 * for every category in it that directly holds items and sold something.
	 *
	 * The category's own entry is inserted at the position the output had
	 * before its sub-categories were visited, so a category always comes
	 * before its sub-categories: the output follows display order (pre-order).
	 */
	private int categoryRevenue(MenuNode category, ListInterface<ReportRow> rows, ListInterface<CategoryTotal> totals) {
		int ownPosition = totals.size();
		boolean holdsItems = false;
		int revenue = 0;
		for (MenuNode child : category.getChildren()) {
			if (child.getType() == EntryType.ITEM) {
				holdsItems = true;
				revenue += revenueOf(child.getEntryId(), rows);
			} else if (child.getType() == EntryType.CATEGORY) {
				revenue += categoryRevenue(child, rows, totals); // recursive case: a sub-category
			}
		}
		if (holdsItems && revenue > 0) {
			totals.add(ownPosition, new CategoryTotal(category.getEntryId(), category.getName(), revenue));
		}
		return revenue;
	}

	/** Linear search of the report rows for one item's revenue: O(r). */
	private static int revenueOf(int menuItemId, ListInterface<ReportRow> rows) {
		int revenue = 0;
		for (ReportRow row : rows) {
			if (row.menuItemId() == menuItemId) {
				revenue += row.revenueCents();
			}
		}
		return revenue;
	}

	// ---------- display ----------

	/**
	 * The whole tree, indented by level, for example:
	 * <pre>
	 * Menu (category)
	 *   Food (category)
	 *     Burgers (category)
	 *       Classic Burger (item, $12.00)
	 *         Cheese (add-on, $1.50)
	 * </pre>
	 */
	@Override
	public String toString() {
		StringBuilder text = new StringBuilder();
		appendTree(root, 0, text);
		return text.toString();
	}

	private void appendTree(MenuNode node, int depth, StringBuilder text) {
		text.append("  ".repeat(depth)).append(node).append('\n');
		for (MenuNode child : node.getChildren()) {
			appendTree(child, depth + 1, text);
		}
	}
}