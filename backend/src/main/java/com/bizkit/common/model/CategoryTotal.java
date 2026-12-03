package com.bizkit.common.model;

// Sales for one menu category in the shift report (shared shape CategoryTotal in
// docs/api.md section 2). Built by MenuTreeInterface.categoryTotals.
public record CategoryTotal(int entryId, String name, int revenueCents) {

    public CategoryTotal {
        if (entryId <= 0) {
            throw new IllegalArgumentException("entryId must be a positive ID, was " + entryId);
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name is required.");
        }
        if (revenueCents < 0) {
            throw new IllegalArgumentException("revenueCents can't be negative, was " + revenueCents);
        }
    }
}