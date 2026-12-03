package com.bizkit.adt.tree;

import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.CategoryTotal;
import com.bizkit.common.model.ReportRow;

/**
 * The menu as a general tree: the ADT (what the tree can do), contract 5.3 in
 * docs/api.md. The root is a category ("Menu"); categories hold categories or
 * items, items hold add-ons. Every child list is kept in displayOrder.
 *
 * Methods that search or total the tree are recursive.
 */
public interface MenuTreeInterface {

	/** The single root category. */
	MenuNode getRoot();

	/**
	 * Adds a new leaf under an existing entry, at its displayOrder position
	 * among the parent's children. Used while loading the tree.
	 *
	 * @throws IllegalArgumentException if the parent doesn't exist, the child's
	 *         type can't go under the parent, the child's entryId is already in
	 *         the tree, or the child already has children
	 */
	void addChild(int parentEntryId, MenuNode child);

	/** The entry with this ID, or null. Recursive. */
	MenuNode findById(int entryId);

	/** The first entry with this name (case-insensitive) in display order, or null. Recursive. */
	MenuNode findByName(String name);

	/**
	 * The item's own price plus the price of each chosen add-on, in cents.
	 * Recursive over the item's subtree; an ID listed twice counts once.
	 *
	 * @param addOnIds the chosen add-ons; null or empty for none
	 * @throws IllegalArgumentException if the entry doesn't exist or isn't an
	 *         item, or a chosen ID isn't an add-on under this item
	 */
	int priceWithAddOns(int itemEntryId, int[] addOnIds);

	/** Number of ITEM entries in the whole tree. Recursive. */
	int countItems();

	/** Number of entries of every type, including the root. Recursive. */
	int size();

	/** Number of levels: 1 for a root alone. Recursive. */
	int height();

	/**
	 * Sales per category for the shift report. Recursive: a category's total
	 * is the revenue of the items directly under it plus the totals of its
	 * sub-categories. Returns one CategoryTotal for every category that
	 * directly holds items, in display order, leaving out zero totals.
	 * Revenue for an item is found in rows by menuItemId; items not in rows
	 * count 0.
	 *
	 * @throws IllegalArgumentException if rows is null
	 */
	ListInterface<CategoryTotal> categoryTotals(ListInterface<ReportRow> rows);
}