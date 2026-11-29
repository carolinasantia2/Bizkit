package com.bizkit.common.model;

// One line of the shift report (shared shape ReportRow in docs/api.md section 2).
// Money is in int cents like everywhere else. rank is 0 until the rows are sorted,
// then withRank gives each row its place (1 = top).
public record ReportRow(int rank, int menuItemId, String name, int quantity, int revenueCents) {

    public ReportRow {
        if (rank < 0) {
            throw new IllegalArgumentException("rank must be 0 (not ranked yet) or positive, was " + rank);
        }
        if (menuItemId <= 0) {
            throw new IllegalArgumentException("menuItemId must be a positive ID, was " + menuItemId);
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name is required.");
        }
        if (quantity < 0 || revenueCents < 0) {
            throw new IllegalArgumentException("quantity and revenueCents can't be negative.");
        }
    }

    // A row that hasn't been ranked yet.
    public static ReportRow unranked(int menuItemId, String name, int quantity, int revenueCents) {
        return new ReportRow(0, menuItemId, name, quantity, revenueCents);
    }

    // Records are immutable, so ranking makes a copy with the new rank.
    public ReportRow withRank(int newRank) {
        return new ReportRow(newRank, menuItemId, name, quantity, revenueCents);
    }
}
