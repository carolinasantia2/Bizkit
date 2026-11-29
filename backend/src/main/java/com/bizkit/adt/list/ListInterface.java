package com.bizkit.adt.list;

import java.util.Iterator;

/**
 * A positional list of entries, numbered from 0 to size() - 1.
 *
 * Used for the checks on a table, the courses on a check, the items in a
 * course, the tables, the shift's paid checks, report rows and the children
 * of a menu node.
 *
 * Rules every implementation follows:
 * - Positions start at 0, like Java arrays.
 * - An out-of-range position throws IndexOutOfBoundsException.
 * - null entries are not allowed and throw IllegalArgumentException.
 * - The list must not be changed while it is being iterated. Record the
 *   positions first, then change the list after the loop.
 *
 * @param <T> the type of entry stored in the list
 */
public interface ListInterface<T> extends Iterable<T> {

	/** Adds an entry at the end of the list. */
	void add(T entry);

	/**
	 * Inserts an entry at a position. Entries at that position and after it
	 * move up by one. Valid positions are 0 to size(); size() adds at the end.
	 */
	void add(int position, T entry);

	/**
	 * Removes and returns the entry at a position. Entries after it move
	 * down by one. Valid positions are 0 to size() - 1.
	 */
	T remove(int position);

	/** Returns the entry at a position without removing it. */
	T get(int position);

	/** Replaces the entry at a position and returns the old entry. */
	T set(int position, T entry);

	/** Returns true if any entry equals the given one. */
	boolean contains(T entry);

	/**
	 * Returns the position of the first entry that equals the given one,
	 * or -1 if there is none.
	 */
	int indexOf(T entry);

	/** Returns the number of entries. */
	int size();

	/** Returns true if the list has no entries. */
	boolean isEmpty();

	/** Removes every entry. */
	void clear();

	/**
	 * Returns our own iterator, which visits entries from position 0 up.
	 * This is what lets the enhanced for loop work: for (T entry : list).
	 */
	@Override
	Iterator<T> iterator();
}
