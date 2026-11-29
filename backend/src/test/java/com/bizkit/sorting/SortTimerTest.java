package com.bizkit.sorting;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.ReportRow;
import com.bizkit.common.model.SortTiming;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SortTimerTest {

    @Test
    void sameSeedGivesSameRows() {
        ListInterface<ReportRow> a = SortTimer.generateRows(50, 7L);
        ListInterface<ReportRow> b = SortTimer.generateRows(50, 7L);
        assertEquals(50, a.size());
        for (int i = 0; i < 50; i++) {
            assertEquals(a.get(i), b.get(i));
        }
    }

    @Test
    void generatedRowsLookRealistic() {
        ListInterface<ReportRow> rows = SortTimer.generateRows(200, SortTimer.SEED);
        for (int i = 0; i < rows.size(); i++) {
            ReportRow r = rows.get(i);
            assertTrue(r.quantity() >= 1 && r.quantity() <= 50);
            assertTrue(r.revenueCents() >= r.quantity() * 100);
            assertTrue(r.revenueCents() <= r.quantity() * 3000);
        }
    }

    @Test
    void bothAlgorithmsGiveTheSameOrder() {
        ListInterface<ReportRow> data = SortTimer.generateRows(2000, 99L);
        ListInterface<ReportRow> byMerge = SortTimer.copyOf(data);
        ListInterface<ReportRow> byInsertion = SortTimer.copyOf(data);
        new MergeSort().sort(byMerge, ReportComparators.byRevenue());
        new InsertionSort().sort(byInsertion, ReportComparators.byRevenue());
        for (int i = 0; i < data.size(); i++) {
            assertEquals(byMerge.get(i), byInsertion.get(i));
        }
    }

    // One result per algorithm per data set, smallest set first, with the right item counts.
    @Test
    void compareReturnsResultsSmallestFirst() {
        SortTimer timer = new SortTimer();
        ListInterface<SortTiming> results = timer.compare(null, new int[] {300, 50}, ReportComparators.byQuantity());
        assertEquals(4, results.size());
        assertEquals("insertion", results.get(0).algorithm());
        assertEquals(50, results.get(0).itemCount());
        assertEquals("merge", results.get(1).algorithm());
        assertEquals(50, results.get(1).itemCount());
        assertEquals(300, results.get(2).itemCount());
        assertEquals(300, results.get(3).itemCount());
    }

    @Test
    void realRowsComeFirst() {
        ListInterface<ReportRow> real = new ArrayBasedList<>();
        real.add(ReportRow.unranked(1, "Soda", 2, 600));
        real.add(ReportRow.unranked(2, "Salmon", 1, 1900));
        ListInterface<SortTiming> results = new SortTimer().compare(real, new int[] {100}, ReportComparators.byRevenue());
        assertEquals(4, results.size());
        assertEquals(2, results.get(0).itemCount());
        assertEquals(100, results.get(2).itemCount());
    }

    @Test
    void timingDoesNotChangeTheInput() {
        ListInterface<ReportRow> data = SortTimer.generateRows(100, 3L);
        ListInterface<ReportRow> before = SortTimer.copyOf(data);
        new SortTimer().compare(data, new int[] {10}, ReportComparators.byQuantity());
        for (int i = 0; i < data.size(); i++) {
            assertEquals(before.get(i), data.get(i));
        }
    }

    @Test
    void sizesAreChecked() {
        SortTimer timer = new SortTimer();
        assertThrows(IllegalArgumentException.class,
                () -> timer.compare(null, new int[] {SortTimer.MAX_SIZE + 1}, ReportComparators.byQuantity()));
        assertThrows(IllegalArgumentException.class,
                () -> timer.compare(null, new int[] {0}, ReportComparators.byQuantity()));
        assertThrows(IllegalArgumentException.class,
                () -> timer.compare(null, null, ReportComparators.byQuantity()));
    }

    @Test
    void reportRowRejectsBadValues() {
        assertThrows(IllegalArgumentException.class, () -> ReportRow.unranked(0, "Soda", 1, 100));
        assertThrows(IllegalArgumentException.class, () -> ReportRow.unranked(1, " ", 1, 100));
        assertThrows(IllegalArgumentException.class, () -> ReportRow.unranked(1, "Soda", -1, 100));
        assertEquals(3, ReportRow.unranked(1, "Soda", 1, 100).withRank(3).rank());
    }
}
