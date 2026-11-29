package com.bizkit.adt.list;

import java.util.ConcurrentModificationException;
import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * Our own iterator for ArrayBasedList. It visits entries from position 0 up
 * by keeping the position of the next entry to return.
 *
 * It implements Java's Iterator interface so the enhanced for loop works.
 * The two exceptions come from java.util because Iterator's contract names
 * them; neither stores data, so the no-collections rule still holds.
 *
 * Fail-fast: if the list is added to, removed from or cleared during the
 * loop, the next call throws ConcurrentModificationException instead of
 * silently skipping or repeating entries.
 *
 * @param <T> the type of entry stored in the list
 */
public class ArrayBasedListIterator<T> implements Iterator<T> {

	private final ArrayBasedList<T> list;
	private int nextPosition;
	private final int expectedChangeCount;

	/** Created by ArrayBasedList.iterator(). */
	ArrayBasedListIterator(ArrayBasedList<T> list) {
		this.list = list;
		this.nextPosition = 0;
		this.expectedChangeCount = list.getChangeCount();
	}

	@Override
	public boolean hasNext() {
		checkNotChanged();
		return nextPosition < list.size();
	}

	@Override
	public T next() {
		if (!hasNext()) {
			throw new NoSuchElementException("No more entries: the iterator has visited all " + list.size());
		}
		T entry = list.get(nextPosition);
		nextPosition++;
		return entry;
	}

	/** Not supported: change the list after the loop, using positions. */
	@Override
	public void remove() {
		throw new UnsupportedOperationException(
				"Iterator remove is not supported. Record the positions, then remove from the highest down.");
	}

	private void checkNotChanged() {
		if (list.getChangeCount() != expectedChangeCount) {
			throw new ConcurrentModificationException("The list was changed during iteration");
		}
	}
}
