package com.bizkit.sorting;

import com.bizkit.adt.list.ListInterface;

// The report and the timer can switch between merge and insertion based on  name.
public interface SortAlgorithm {

    // "merge" or "insertion".
    String name();

    // Sorts the list in place using only get, set and size.
    <T> void sort(ListInterface<T> list, SortComparator<? super T> comparator);

    // Looks an algorithm up by the name the API uses.
    static SortAlgorithm forName(String name) {
        if ("merge".equals(name)) {
            return new MergeSort();
        }
        if ("insertion".equals(name)) {
            return new InsertionSort();
        }
        throw new IllegalArgumentException("algorithm must be merge or insertion, was " + name);
    }
}
