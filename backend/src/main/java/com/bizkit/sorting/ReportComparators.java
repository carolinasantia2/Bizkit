package com.bizkit.sorting;

import com.bizkit.common.model.ReportRow;

// The two ways the shift report can be sorted sortBy quantity or sortBy revenue.
// Both put the biggest first. If tied then goes to the other measure, then to name,
// then to menuItemId, so the order is always the same whichever algorithm runs.
public final class ReportComparators {

    private ReportComparators() {
    }

    // Most sold first
    public static SortComparator<ReportRow> byQuantity() {
        return (a, b) -> {
            if (a.quantity() != b.quantity()) {
                return Integer.compare(b.quantity(), a.quantity());
            }
            if (a.revenueCents() != b.revenueCents()) {
                return Integer.compare(b.revenueCents(), a.revenueCents());
            }
            return byName(a, b);
        };
    }

    // Most revenue first
    public static SortComparator<ReportRow> byRevenue() {
        return (a, b) -> {
            if (a.revenueCents() != b.revenueCents()) {
                return Integer.compare(b.revenueCents(), a.revenueCents());
            }
            if (a.quantity() != b.quantity()) {
                return Integer.compare(b.quantity(), a.quantity());
            }
            return byName(a, b);
        };
    }

    public static SortComparator<ReportRow> forKey(String sortBy) {
        if ("quantity".equals(sortBy)) {
            return byQuantity();
        }
        if ("revenue".equals(sortBy)) {
            return byRevenue();
        }
        throw new IllegalArgumentException("sortBy must be quantity or revenue, was " + sortBy);
    }

    private static int byName(ReportRow a, ReportRow b) {
        int byName = a.name().compareToIgnoreCase(b.name());
        if (byName != 0) {
            return byName;
        }
        return Integer.compare(a.menuItemId(), b.menuItemId());
    }
}
