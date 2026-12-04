package com.bizkit.shift;

import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.CategoryTotal;
import com.bizkit.common.model.ReportRow;
import com.bizkit.menu.MenuService;
import org.springframework.stereotype.Component;

// Per-category revenue for the shift report, from the MenuTree's recursive
// categoryTotals, using the menu loaded by MenuService.
@Component
public class CategoryTotalsSourceImpl implements CategoryTotalsSource {

    private final MenuService menu;

    public CategoryTotalsSourceImpl(MenuService menu) {
        this.menu = menu;
    }

    @Override
    public ListInterface<CategoryTotal> categoryTotals(ListInterface<ReportRow> rows) {
        return menu.tree().categoryTotals(rows);
    }
}
