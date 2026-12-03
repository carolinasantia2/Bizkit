package com.bizkit.adt.tree;

/**
 * The three kinds of menu entry. Matches the disjoint, total subtype
 * hierarchy of MENU_ENTRY in the ERD, whose discriminator column entryType
 * stores the one-letter code.
 */
public enum EntryType {

	/** A menu or group, such as Food or Burgers. Holds categories or items. */
	CATEGORY('C'),

	/** Something a guest orders, such as Classic Burger. Holds add-ons. */
	ITEM('I'),

	/** A modifier under an item, such as Cheese. */
	ADD_ON('A');

	private final char code;

	EntryType(char code) {
		this.code = code;
	}

	/** The letter stored in MENU_ENTRY.entryType. */
	public char getCode() {
		return code;
	}

	/** Converts the stored letter back, for loading the tree from the database. */
	public static EntryType fromCode(char code) {
		for (EntryType type : values()) {
			if (type.code == code) {
				return type;
			}
		}
		throw new IllegalArgumentException("Unknown entry type code '" + code + "' (expected C, I or A)");
	}

	/**
	 * Whether an entry of this type may have a child of the given type:
	 * categories hold categories or items, items hold add-ons, and add-ons may
	 * hold add-ons (not used by the seed menu, but priceWithAddOns handles it).
	 */
	public boolean canHold(EntryType childType) {
		switch (this) {
			case CATEGORY:
				return childType == CATEGORY || childType == ITEM;
			case ITEM:
			case ADD_ON:
				return childType == ADD_ON;
			default:
				return false;
		}
	}
}