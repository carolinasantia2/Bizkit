package com.bizkit.adt.tree;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;

/**
 * One node of the menu tree: a category, item or add-on, plus its children.
 *
 * The children are kept in the team's own List ADT, in displayOrder. Add
 * children only through MenuTreeInterface.addChild, which checks the type
 * rules and keeps that order; getChildren is for reading and iterating.
 *
 * Two nodes are equal when they have the same entryId, so contains and
 * indexOf on a ListInterface of nodes work by ID.
 */
public class MenuNode {

	/** defaultCourseId when an entry has no default course. */
	public static final int NO_COURSE = -1;

	private static final int MAX_NAME_LENGTH = 60;

	private final int entryId;
	private final String name;
	private final EntryType type;
	private final int priceCents;
	private final int defaultCourseId;
	private final boolean available;
	private final int displayOrder;
	private final ListInterface<MenuNode> children;

	private MenuNode(int entryId, String name, EntryType type, int priceCents, int defaultCourseId,
			boolean available, int displayOrder) {
		if (entryId <= 0) {
			throw new IllegalArgumentException("entryId must be a positive ID, was " + entryId);
		}
		if (name == null || name.isBlank()) {
			throw new IllegalArgumentException("name is required.");
		}
		if (name.length() > MAX_NAME_LENGTH) {
			throw new IllegalArgumentException("name can be at most " + MAX_NAME_LENGTH + " characters.");
		}
		if (type == null) {
			throw new IllegalArgumentException("type is required.");
		}
		if (priceCents < 0) {
			throw new IllegalArgumentException("priceCents can't be negative, was " + priceCents);
		}
		if (defaultCourseId != NO_COURSE && defaultCourseId <= 0) {
			throw new IllegalArgumentException("defaultCourseId must be a positive ID or NO_COURSE, was " + defaultCourseId);
		}
		if (displayOrder <= 0) {
			throw new IllegalArgumentException("displayOrder must be 1 or more, was " + displayOrder);
		}
		this.entryId = entryId;
		this.name = name;
		this.type = type;
		this.priceCents = priceCents;
		this.defaultCourseId = defaultCourseId;
		this.available = available;
		this.displayOrder = displayOrder;
		this.children = new ArrayBasedList<>();
	}

	/** A menu or group, such as Food or Burgers. Categories have no price. */
	public static MenuNode category(int entryId, String name, int displayOrder) {
		return new MenuNode(entryId, name, EntryType.CATEGORY, 0, NO_COURSE, true, displayOrder);
	}

	/** An orderable item. Use NO_COURSE for items without a default course, such as drinks. */
	public static MenuNode item(int entryId, String name, int displayOrder, int priceCents, int defaultCourseId,
			boolean available) {
		return new MenuNode(entryId, name, EntryType.ITEM, priceCents, defaultCourseId, available, displayOrder);
	}

	/** An add-on (modifier) under an item. 0 cents for free add-ons. */
	public static MenuNode addOn(int entryId, String name, int displayOrder, int priceCents) {
		return new MenuNode(entryId, name, EntryType.ADD_ON, priceCents, NO_COURSE, true, displayOrder);
	}

	public int getEntryId() {
		return entryId;
	}

	public String getName() {
		return name;
	}

	public EntryType getType() {
		return type;
	}

	/** The entry's own price in cents; 0 for categories. */
	public int getPriceCents() {
		return priceCents;
	}

	/** The item's default course, or NO_COURSE. */
	public int getDefaultCourseId() {
		return defaultCourseId;
	}

	/** False when an item is sold out. Always true for categories and add-ons. */
	public boolean isAvailable() {
		return available;
	}

	public int getDisplayOrder() {
		return displayOrder;
	}

	/** The children, in displayOrder. Read or iterate only; add through the tree. */
	public ListInterface<MenuNode> getChildren() {
		return children;
	}

	public boolean isLeaf() {
		return children.isEmpty();
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof MenuNode && ((MenuNode) other).entryId == entryId;
	}

	@Override
	public int hashCode() {
		return Integer.hashCode(entryId);
	}

	/** For example "Classic Burger (item, $12.00)". */
	@Override
	public String toString() {
		String kind = type.name().toLowerCase().replace('_', '-');
		if (type == EntryType.CATEGORY) {
			return name + " (" + kind + ")";
		}
		return name + " (" + kind + ", " + formatCents(priceCents) + (available ? "" : ", sold out") + ")";
	}

	static String formatCents(int cents) {
		return "$" + (cents / 100) + "." + (cents % 100 < 10 ? "0" : "") + (cents % 100);
	}
}