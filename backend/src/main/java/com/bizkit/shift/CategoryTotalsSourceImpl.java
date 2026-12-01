package com.bizkit.shift;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.CategoryTotal;
import com.bizkit.common.model.ReportRow;
import org.springframework.stereotype.Component;

// replaced by MenuTree.categoryTotals when #7 lands
@Component
public class CategoryTotalsSourceImpl implements CategoryTotalsSource {

    @Override
    public ListInterface<CategoryTotal> categoryTotals(ListInterface<ReportRow> rows) {
        return new ArrayBasedList<>();
    }
}
