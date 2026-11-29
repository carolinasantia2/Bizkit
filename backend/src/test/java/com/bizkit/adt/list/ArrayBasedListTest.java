package com.bizkit.adt.list;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ConcurrentModificationException;
import java.util.Iterator;
import java.util.NoSuchElementException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ArrayBasedListTest {

	private ArrayBasedList<String> list;

	@BeforeEach
	void setUp() {
		list = new ArrayBasedList<>();
	}

	/** Builds a list holding the given entries, in order. */
	private static ArrayBasedList<String> listOf(String... values) {
		ArrayBasedList<String> result = new ArrayBasedList<>();
		for (String value : values) {
			result.add(value);
		}
		return result;
	}

	@Nested
	class EmptyList {

		@Test
		void startsEmpty() {
			assertTrue(list.isEmpty());
			assertEquals(0, list.size());
			assertEquals("[]", list.toString());
		}

		@Test
		void getAndRemoveAreOutOfRange() {
			assertThrows(IndexOutOfBoundsException.class, () -> list.get(0));
			assertThrows(IndexOutOfBoundsException.class, () -> list.remove(0));
			assertThrows(IndexOutOfBoundsException.class, () -> list.set(0, "x"));
		}

		@Test
		void addAtPositionZeroWorks() {
			list.add(0, "Caesar");
			assertEquals("[Caesar]", list.toString());
		}

		@Test
		void iteratorHasNothing() {
			Iterator<String> it = list.iterator();
			assertFalse(it.hasNext());
			assertThrows(NoSuchElementException.class, it::next);
		}

		@Test
		void searchFindsNothing() {
			assertFalse(list.contains("Caesar"));
			assertEquals(-1, list.indexOf("Caesar"));
		}
	}

	@Nested
	class Adding {

		@Test
		void addAppendsAtTheEnd() {
			list.add("Caesar");
			list.add("parm");
			list.add("carbonara");
			assertEquals("[Caesar, parm, carbonara]", list.toString());
			assertEquals(3, list.size());
			assertFalse(list.isEmpty());
		}

		@Test
		void addAtStartShiftsEverythingUp() {
			list = listOf("parm", "carbonara");
			list.add(0, "Caesar");
			assertEquals("[Caesar, parm, carbonara]", list.toString());
		}

		@Test
		void addInMiddleShiftsLaterEntriesUp() {
			list = listOf("Caesar", "carbonara");
			list.add(1, "parm");
			assertEquals("[Caesar, parm, carbonara]", list.toString());
		}

		@Test
		void addAtSizeAddsAtTheEnd() {
			list = listOf("Caesar", "parm");
			list.add(2, "carbonara");
			assertEquals("[Caesar, parm, carbonara]", list.toString());
		}

		@Test
		void addPastTheEndIsOutOfRange() {
			list = listOf("Caesar");
			assertThrows(IndexOutOfBoundsException.class, () -> list.add(2, "parm"));
			assertThrows(IndexOutOfBoundsException.class, () -> list.add(-1, "parm"));
			assertEquals("[Caesar]", list.toString());
		}

		@Test
		void growsPastItsStartingCapacity() {
			ArrayBasedList<Integer> numbers = new ArrayBasedList<>(2);
			for (int i = 0; i < 1000; i++) {
				numbers.add(i);
			}
			assertEquals(1000, numbers.size());
			for (int i = 0; i < 1000; i++) {
				assertEquals(i, numbers.get(i));
			}
		}

		@Test
		void growsWhenInsertingInTheMiddleOfAFullArray() {
			list = new ArrayBasedList<>(2);
			list.add("Caesar");
			list.add("carbonara");
			list.add(1, "parm");
			assertEquals("[Caesar, parm, carbonara]", list.toString());
		}

		@Test
		void rejectsBadCapacity() {
			assertThrows(IllegalArgumentException.class, () -> new ArrayBasedList<String>(0));
		}
	}

	@Nested
	class Removing {

		@Test
		void removeFromStartShiftsEverythingDown() {
			list = listOf("Caesar", "parm", "carbonara");
			assertEquals("Caesar", list.remove(0));
			assertEquals("[parm, carbonara]", list.toString());
		}

		@Test
		void removeFromMiddleShiftsLaterEntriesDown() {
			list = listOf("Caesar", "parm", "carbonara");
			assertEquals("parm", list.remove(1));
			assertEquals("[Caesar, carbonara]", list.toString());
		}

		@Test
		void removeFromEnd() {
			list = listOf("Caesar", "parm", "carbonara");
			assertEquals("carbonara", list.remove(2));
			assertEquals("[Caesar, parm]", list.toString());
		}

		@Test
		void removeOnlyEntryLeavesEmptyList() {
			list = listOf("Caesar");
			list.remove(0);
			assertTrue(list.isEmpty());
		}

		@Test
		void removeOutOfRangeChangesNothing() {
			list = listOf("Caesar", "parm");
			assertThrows(IndexOutOfBoundsException.class, () -> list.remove(2));
			assertThrows(IndexOutOfBoundsException.class, () -> list.remove(-1));
			assertEquals("[Caesar, parm]", list.toString());
		}

		@Test
		void outOfRangeMessageNamesPositionAndSize() {
			list = listOf("Caesar", "parm", "carbonara");
			IndexOutOfBoundsException e = assertThrows(IndexOutOfBoundsException.class, () -> list.get(5));
			assertTrue(e.getMessage().contains("Position 5"));
			assertTrue(e.getMessage().contains("size 3"));
		}

		@Test
		void clearEmptiesTheListAndItCanBeReused() {
			list = listOf("Caesar", "parm");
			list.clear();
			assertTrue(list.isEmpty());
			list.add("tiramisu");
			assertEquals("[tiramisu]", list.toString());
		}
	}

	@Nested
	class GetAndSet {

		@Test
		void getReturnsEntryWithoutRemovingIt() {
			list = listOf("Caesar", "parm");
			assertEquals("parm", list.get(1));
			assertEquals(2, list.size());
		}

		@Test
		void setReplacesAndReturnsOldEntry() {
			list = listOf("Caesar", "parm");
			assertEquals("parm", list.set(1, "carbonara"));
			assertEquals("[Caesar, carbonara]", list.toString());
			assertEquals(2, list.size());
		}

		@Test
		void getAndSetOutOfRange() {
			list = listOf("Caesar");
			assertThrows(IndexOutOfBoundsException.class, () -> list.get(1));
			assertThrows(IndexOutOfBoundsException.class, () -> list.get(-1));
			assertThrows(IndexOutOfBoundsException.class, () -> list.set(1, "parm"));
		}
	}

	@Nested
	class Searching {

		@Test
		void indexOfFindsFirstMatch() {
			list = listOf("Soda", "Caesar", "Soda");
			assertEquals(0, list.indexOf("Soda"));
			assertEquals(1, list.indexOf("Caesar"));
		}

		@Test
		void indexOfUsesEqualsNotSameObject() {
			list = listOf("Caesar");
			String sameText = new String("Caesar");
			assertEquals(0, list.indexOf(sameText));
			assertTrue(list.contains(sameText));
		}

		@Test
		void missingEntryGivesMinusOne() {
			list = listOf("Caesar", "parm");
			assertEquals(-1, list.indexOf("tiramisu"));
			assertFalse(list.contains("tiramisu"));
		}

		@Test
		void removedEntryIsNoLongerFound() {
			list = listOf("Caesar", "parm");
			list.remove(1);
			assertFalse(list.contains("parm"));
		}
	}

	@Nested
	class NullEntries {

		@Test
		void addAndSetRejectNull() {
			list = listOf("Caesar");
			assertThrows(IllegalArgumentException.class, () -> list.add(null));
			assertThrows(IllegalArgumentException.class, () -> list.add(0, null));
			assertThrows(IllegalArgumentException.class, () -> list.set(0, null));
			assertEquals("[Caesar]", list.toString());
		}

		@Test
		void searchRejectsNull() {
			assertThrows(IllegalArgumentException.class, () -> list.contains(null));
			assertThrows(IllegalArgumentException.class, () -> list.indexOf(null));
		}
	}

	@Nested
	class Iterating {

		@Test
		void enhancedForLoopVisitsEntriesInOrder() {
			list = listOf("Caesar", "parm", "carbonara");
			StringBuilder visited = new StringBuilder();
			for (String entry : list) {
				visited.append(entry).append(";");
			}
			assertEquals("Caesar;parm;carbonara;", visited.toString());
		}

		@Test
		void iteratorStopsAtTheEnd() {
			list = listOf("Caesar");
			Iterator<String> it = list.iterator();
			assertTrue(it.hasNext());
			assertEquals("Caesar", it.next());
			assertFalse(it.hasNext());
			assertThrows(NoSuchElementException.class, it::next);
		}

		@Test
		void twoIteratorsAreIndependent() {
			list = listOf("Caesar", "parm");
			Iterator<String> first = list.iterator();
			Iterator<String> second = list.iterator();
			first.next();
			assertEquals("Caesar", second.next());
			assertEquals("parm", first.next());
		}

		@Test
		void iteratorRemoveIsNotSupported() {
			list = listOf("Caesar");
			Iterator<String> it = list.iterator();
			it.next();
			assertThrows(UnsupportedOperationException.class, it::remove);
		}

		@Test
		void changingTheListDuringALoopIsCaught() {
			list = listOf("Caesar", "parm", "carbonara");
			assertThrows(ConcurrentModificationException.class, () -> {
				for (String entry : list) {
					if (entry.equals("parm")) {
						list.remove(1);
					}
				}
			});
		}

		@Test
		void setDuringALoopIsAllowed() {
			list = listOf("Caesar", "parm");
			int position = 0;
			for (String entry : list) {
				list.set(position, entry.toUpperCase());
				position++;
			}
			assertEquals("[CAESAR, PARM]", list.toString());
		}
	}

	/**
	 * The multi-select move from api.md section 5.1: record the selected
	 * positions while iterating, remove from the highest down, and restore
	 * in ascending order on Undo.
	 */
	@Nested
	class MultiSelectMove {

		@Test
		void removeHighestFirstThenRestoreAscending() {
			list = listOf("Caesar", "parm", "carbonara", "tiramisu");

			// 1. Record the selected positions while iterating (ascending).
			ArrayBasedList<Integer> selected = new ArrayBasedList<>();
			int position = 0;
			for (String entry : list) {
				if (entry.equals("parm") || entry.equals("carbonara")) {
					selected.add(position);
				}
				position++;
			}
			assertEquals("[1, 2]", selected.toString());

			// 2. Remove from the highest recorded position down.
			ArrayBasedList<String> removed = new ArrayBasedList<>();
			for (int i = selected.size() - 1; i >= 0; i--) {
				removed.add(0, list.remove(selected.get(i)));
			}
			assertEquals("[Caesar, tiramisu]", list.toString());
			assertEquals("[parm, carbonara]", removed.toString());

			// 3. Undo: re-insert at the original positions, ascending.
			for (int i = 0; i < selected.size(); i++) {
				list.add(selected.get(i), removed.get(i));
			}
			assertEquals("[Caesar, parm, carbonara, tiramisu]", list.toString());
		}

		@Test
		void removingLowestFirstWouldRemoveTheWrongItem() {
			// Shows why the order matters: after removing position 1, the old
			// position 2 (carbonara) has shifted down to 1.
			list = listOf("Caesar", "parm", "carbonara", "tiramisu");
			list.remove(1);
			assertEquals("tiramisu", list.remove(2));
			assertEquals("[Caesar, carbonara]", list.toString());
		}

		@Test
		void nonAdjacentSelectionRoundTrips() {
			list = listOf("a", "b", "c", "d", "e", "f");
			int[] selected = { 0, 2, 5 };
			String[] removed = new String[selected.length];
			for (int i = selected.length - 1; i >= 0; i--) {
				removed[i] = list.remove(selected[i]);
			}
			assertEquals("[b, d, e]", list.toString());
			for (int i = 0; i < selected.length; i++) {
				list.add(selected[i], removed[i]);
			}
			assertEquals("[a, b, c, d, e, f]", list.toString());
		}

		@Test
		void movedEntriesKeepTheirIdentity() {
			Object item = new Object();
			ArrayBasedList<Object> source = new ArrayBasedList<>();
			ArrayBasedList<Object> target = new ArrayBasedList<>();
			source.add(item);
			target.add(source.remove(0));
			assertSame(item, target.get(0));
			assertTrue(source.isEmpty());
		}
	}
}
