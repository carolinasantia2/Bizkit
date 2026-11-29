package com.bizkit.sorting;

import com.bizkit.adt.list.ListInterface;

// Insertion sort: take each entry in turn and slide it left past every larger
// entry until it's in place. O(n^2) in the worst case scenario (reverse order). 
// O(n) when the list is already sorted because nothing has to move.

public final class InsertionSort implements SortAlgorithm {

    @Override
    public String name() {
        return "insertion";
    }

    @Override
    public <T> void sort(ListInterface<T> list, SortComparator<? super T> comparator) {
        if (list == null || comparator == null) {
            throw new IllegalArgumentException("list and comparator are required.");
        }
        for (int i = 1; i < list.size(); i++) {
            T current = list.get(i);
            int j = i - 1;
            // Shift larger entries one place right to open a gap for current.
            while (j >= 0 && comparator.compare(list.get(j), current) > 0) {
                list.set(j + 1, list.get(j));
                j--;
            }
            list.set(j + 1, current);
        }
    }
}
