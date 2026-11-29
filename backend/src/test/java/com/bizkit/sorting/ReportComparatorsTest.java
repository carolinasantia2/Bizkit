package com.bizkit.sorting;

import com.bizkit.common.model.ReportRow;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportComparatorsTest {

    private static final ReportRow FRIES = ReportRow.unranked(1, "Fries", 3, 900);
    private static final ReportRow SODA = ReportRow.unranked(2, "Soda", 3, 600);
    private static final ReportRow SALAD = ReportRow.unranked(3, "salad", 1, 900);

    @Test
    void byQuantityPutsMostSoldFirst() {
        assertTrue(ReportComparators.byQuantity().compare(FRIES, SALAD) < 0);
    }

    @Test
    void quantityTieGoesToRevenue() {
        assertTrue(ReportComparators.byQuantity().compare(FRIES, SODA) < 0);
    }

    @Test
    void revenueTieGoesToQuantity() {
        assertTrue(ReportComparators.byRevenue().compare(FRIES, SALAD) < 0);
    }

    @Test
    void fullTieGoesToNameIgnoringCaseThenId() {
        ReportRow a = ReportRow.unranked(5, "apple", 1, 100);
        ReportRow b = ReportRow.unranked(6, "Banana", 1, 100);
        assertTrue(ReportComparators.byRevenue().compare(a, b) < 0);
        ReportRow sameName = ReportRow.unranked(7, "Apple", 1, 100);
        assertTrue(ReportComparators.byRevenue().compare(a, sameName) < 0);
        assertEquals(0, ReportComparators.byRevenue().compare(a, a));
    }

    @Test
    void forKeyMatchesTheApiValues() {
        assertTrue(ReportComparators.forKey("quantity").compare(FRIES, SALAD) < 0);
        assertTrue(ReportComparators.forKey("revenue").compare(FRIES, SODA) < 0);
        assertThrows(IllegalArgumentException.class, () -> ReportComparators.forKey("price"));
        assertThrows(IllegalArgumentException.class, () -> ReportComparators.forKey(null));
    }

    @Test
    void forNameFindsBothAlgorithms() {
        assertEquals("merge", SortAlgorithm.forName("merge").name());
        assertEquals("insertion", SortAlgorithm.forName("insertion").name());
        assertThrows(IllegalArgumentException.class, () -> SortAlgorithm.forName("bubble"));
    }
}
