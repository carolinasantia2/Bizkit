package com.bizkit.shift;

import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.CategoryTotal;
import com.bizkit.common.model.ReportRow;

// Provides per-category revenue totals for the shift report.
public interface CategoryTotalsSource {
    ListInterface<CategoryTotal> categoryTotals(ListInterface<ReportRow> rows);
}
