package com.bizkit.sorting;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.ReportRow;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The same tests for both algorithms. InsertionSortTest and MergeSortTest just
// say which algorithm to use, so the two always get checked against the same cases.
abstract class SortAlgorithmContractTest {

    abstract SortAlgorithm algorithm();

    private static final SortComparator<Integer> ASCENDING = (a, b) -> Integer.compare(a, b);

    private static ListInterface<Integer> listOf(int... values) {
        ListInterface<Integer> list = new ArrayBasedList<>();
        for (int v : values) {
            list.add(v);
        }
        return list;
    }

    private static void assertOrder(ListInterface<Integer> list, int... expected) {
        assertEquals(expected.length, list.size());
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], (int) list.get(i));
        }
    }

    @Test
    void emptyListStaysEmpty() {
        ListInterface<Integer> list = listOf();
        algorithm().sort(list, ASCENDING);
        assertEquals(0, list.size());
    }

    @Test
    void oneElementIsUnchanged() {
        ListInterface<Integer> list = listOf(7);
        algorithm().sort(list, ASCENDING);
        assertOrder(list, 7);
    }

    @Test
    void alreadySortedStaysSorted() {
        ListInterface<Integer> list = listOf(1, 2, 3, 4, 5);
        algorithm().sort(list, ASCENDING);
        assertOrder(list, 1, 2, 3, 4, 5);
    }

    @Test
    void reverseSortedGetsSorted() {
        ListInterface<Integer> list = listOf(5, 4, 3, 2, 1);
        algorithm().sort(list, ASCENDING);
        assertOrder(list, 1, 2, 3, 4, 5);
    }

    @Test
    void duplicatesAreKept() {
        ListInterface<Integer> list = listOf(3, 1, 3, 2, 1, 3);
        algorithm().sort(list, ASCENDING);
        assertOrder(list, 1, 1, 2, 3, 3, 3);
    }

    @Test
    void sortsRandomData() {
        ListInterface<ReportRow> rows = SortTimer.generateRows(500, 42L);
        algorithm().sort(rows, ReportComparators.byQuantity());
        for (int i = 1; i < rows.size(); i++) {
            assertTrue(ReportComparators.byQuantity().compare(rows.get(i - 1), rows.get(i)) <= 0);
        }
    }

    // Stable: rows with the same quantity keep their original order. The comparator
    // here only looks at quantity, so the IDs show whether the order was kept.
    @Test
    void isStable() {
        ListInterface<ReportRow> rows = new ArrayBasedList<>();
        rows.add(ReportRow.unranked(1, "A", 2, 100));
        rows.add(ReportRow.unranked(2, "B", 5, 100));
        rows.add(ReportRow.unranked(3, "C", 2, 100));
        rows.add(ReportRow.unranked(4, "D", 5, 100));
        rows.add(ReportRow.unranked(5, "E", 2, 100));
        algorithm().sort(rows, (a, b) -> Integer.compare(b.quantity(), a.quantity()));
        int[] expectedIds = {2, 4, 1, 3, 5};
        for (int i = 0; i < expectedIds.length; i++) {
            assertEquals(expectedIds[i], rows.get(i).menuItemId());
        }
    }

    // Wireframe 3.3 style data: two items sold twice, ties broken by revenue then name.
    @Test
    void sortsReportByQuantity() {
        ListInterface<ReportRow> rows = sampleReport();
        algorithm().sort(rows, ReportComparators.byQuantity());
        assertNames(rows, "Soda", "Fries", "Salmon", "Burger", "Lemonade");
    }

    @Test
    void sortsReportByRevenue() {
        ListInterface<ReportRow> rows = sampleReport();
        algorithm().sort(rows, ReportComparators.byRevenue());
        assertNames(rows, "Salmon", "Burger", "Soda", "Fries", "Lemonade");
    }

    @Test
    void rejectsNulls() {
        assertThrows(IllegalArgumentException.class, () -> algorithm().sort(null, ASCENDING));
        assertThrows(IllegalArgumentException.class, () -> algorithm().sort(listOf(1, 2), null));
    }

    // By quantity: Soda and Fries both sold 2, and Soda wins on revenue (600 vs 500).
    // Salmon, Burger and Lemonade all sold 1, so revenue decides between them.
    // By revenue it's simply 1900, 1400, 600, 500, 400.
    private static ListInterface<ReportRow> sampleReport() {
        ListInterface<ReportRow> rows = new ArrayBasedList<>();
        rows.add(ReportRow.unranked(10, "Burger", 1, 1400));
        rows.add(ReportRow.unranked(11, "Fries", 2, 500));
        rows.add(ReportRow.unranked(12, "Lemonade", 1, 400));
        rows.add(ReportRow.unranked(13, "Salmon", 1, 1900));
        rows.add(ReportRow.unranked(14, "Soda", 2, 600));
        return rows;
    }

    private static void assertNames(ListInterface<ReportRow> rows, String... names) {
        assertEquals(names.length, rows.size());
        for (int i = 0; i < names.length; i++) {
            assertEquals(names[i], rows.get(i).name());
        }
    }
}
