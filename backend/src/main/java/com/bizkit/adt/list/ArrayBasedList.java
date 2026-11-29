package com.bizkit.adt.list;

import java.util.Iterator;

/**
 * ListInterface implemented with a resizable array.
 *
 * Entries sit in positions 0 to size - 1 of the array with no gaps. When the
 * array is full, it is replaced by one twice as large and the entries are
 * copied across.
 *
 * Running times:
 * - get, set, size, isEmpty: O(1)
 * - add at the end: O(1) usually, O(n) when the array grows
 * - add or remove at a position: O(n), because later entries shift
 * - contains, indexOf: O(n)
 *
 * Array-based was chosen over linked because the shift report's sorts call
 * get and set by position, which are O(1) here and O(n) on a linked list.
 *
 * @param <T> the type of entry stored in the list
 */
public class ArrayBasedList<T> implements ListInterface<T> {

	private static final int DEFAULT_CAPACITY = 10;

	private T[] entries;
	private int size;

	/**
	 * Counts structural changes (add, remove, clear). The iterator compares it
	 * with the value it started with, to catch a list changed mid-loop.
	 */
	private int changeCount;

	/** Creates an empty list. */
	public ArrayBasedList() {
		this(DEFAULT_CAPACITY);
	}

	/** Creates an empty list with room for the given number of entries. */
	public ArrayBasedList(int initialCapacity) {
		if (initialCapacity < 1) {
			throw new IllegalArgumentException("Initial capacity must be at least 1, got " + initialCapacity);
		}
		// Java can't create a generic array directly, so we create an Object
		// array and cast it. This is safe because only T values are ever stored.
		@SuppressWarnings("unchecked")
		T[] array = (T[]) new Object[initialCapacity];
		entries = array;
		size = 0;
		changeCount = 0;
	}

	@Override
	public void add(T entry) {
		add(size, entry);
	}

	@Override
	public void add(int position, T entry) {
		checkNotNull(entry);
		if (position < 0 || position > size) {
			throw outOfRange(position, "0 to " + size);
		}
		ensureRoom();
		// Shift entries up by one, starting from the end, to open a gap.
		for (int i = size; i > position; i--) {
			entries[i] = entries[i - 1];
		}
		entries[position] = entry;
		size++;
		changeCount++;
	}

	@Override
	public T remove(int position) {
		checkPosition(position);
		T removed = entries[position];
		// Shift later entries down by one to close the gap.
		for (int i = position; i < size - 1; i++) {
			entries[i] = entries[i + 1];
		}
		size--;
		entries[size] = null; // drop the leftover reference so it can be garbage collected
		changeCount++;
		return removed;
	}

	@Override
	public T get(int position) {
		checkPosition(position);
		return entries[position];
	}

	@Override
	public T set(int position, T entry) {
		checkNotNull(entry);
		checkPosition(position);
		T old = entries[position];
		entries[position] = entry;
		return old;
	}

	@Override
	public boolean contains(T entry) {
		return indexOf(entry) != -1;
	}

	@Override
	public int indexOf(T entry) {
		checkNotNull(entry);
		for (int i = 0; i < size; i++) {
			if (entry.equals(entries[i])) {
				return i;
			}
		}
		return -1;
	}

	@Override
	public int size() {
		return size;
	}

	@Override
	public boolean isEmpty() {
		return size == 0;
	}

	@Override
	public void clear() {
		for (int i = 0; i < size; i++) {
			entries[i] = null;
		}
		size = 0;
		changeCount++;
	}

	@Override
	public Iterator<T> iterator() {
		return new ArrayBasedListIterator<>(this);
	}

	/** Shows the entries in order, for example [Caesar, parm, carbonara]. */
	@Override
	public String toString() {
		StringBuilder text = new StringBuilder("[");
		for (int i = 0; i < size; i++) {
			if (i > 0) {
				text.append(", ");
			}
			text.append(entries[i]);
		}
		return text.append("]").toString();
	}

	/** Used by the iterator to notice changes made during a loop. */
	int getChangeCount() {
		return changeCount;
	}

	// ---------- helpers ----------

	/** Doubles the array when it is full. */
	private void ensureRoom() {
		if (size < entries.length) {
			return;
		}
		@SuppressWarnings("unchecked")
		T[] bigger = (T[]) new Object[entries.length * 2];
		for (int i = 0; i < size; i++) {
			bigger[i] = entries[i];
		}
		entries = bigger;
	}

	private void checkPosition(int position) {
		if (position < 0 || position >= size) {
			throw outOfRange(position, size == 0 ? "none, the list is empty" : "0 to " + (size - 1));
		}
	}

	private IndexOutOfBoundsException outOfRange(int position, String validRange) {
		return new IndexOutOfBoundsException(
				"Position " + position + " is out of range (size " + size + ", valid: " + validRange + ")");
	}

	private static void checkNotNull(Object entry) {
		if (entry == null) {
			throw new IllegalArgumentException("null entries are not allowed");
		}
	}
}
