package com.bizkit.sorting;

import com.bizkit.adt.list.ListInterface;

// Merge sort splits the entries in half then sort each half and merge the two
// sorted halves. Every level of splitting has O(n) and there are
// about log n levels, so it's O(n log n) whatever order the input be.
// We copy the entries into a plain array, sort there and add them back with set.

public final class MergeSort implements SortAlgorithm {

    @Override
    public String name() {
        return "merge";
    }

    @Override
    public <T> void sort(ListInterface<T> list, SortComparator<? super T> comparator) {
        if (list == null || comparator == null) {
            throw new IllegalArgumentException("list and comparator are required.");
        }
        int n = list.size();
        if (n < 2) {
            return;
        }
        Object[] entries = new Object[n];
        for (int i = 0; i < n; i++) {
            entries[i] = list.get(i);
        }
        Object[] temp = new Object[n];
        mergeSort(entries, temp, 0, n - 1, comparator);
        for (int i = 0; i < n; i++) {
            list.set(i, cast(entries[i]));
        }
    }

    // Sorts entries[first..last] (both inclusive).
    private static <T> void mergeSort(Object[] entries, Object[] temp, int first, int last,
                                      SortComparator<? super T> comparator) {
        if (first >= last) {
            return;
        }
        int mid = first + (last - first) / 2;
        mergeSort(entries, temp, first, mid, comparator);
        mergeSort(entries, temp, mid + 1, last, comparator);
        merge(entries, temp, first, mid, last, comparator);
    }

    // Merges the two sorted runs [first..mid] and [mid+1..last].
    private static <T> void merge(Object[] entries, Object[] temp, int first, int mid, int last,
                                  SortComparator<? super T> comparator) {
        int left = first;
        int right = mid + 1;
        int out = first;
        while (left <= mid && right <= last) {
            T a = cast(entries[left]);
            T b = cast(entries[right]);
            // <= takes from the left run on a tie, which keeps equal entries in order (stable).
            if (comparator.compare(a, b) <= 0) {
                temp[out++] = entries[left++];
            } else {
                temp[out++] = entries[right++];
            }
        }
        while (left <= mid) {
            temp[out++] = entries[left++];
        }
        while (right <= last) {
            temp[out++] = entries[right++];
        }
        for (int i = first; i <= last; i++) {
            entries[i] = temp[i];
        }
    }

    // Every entry came out of a ListInterface<T>, so this cast is always safe.
    @SuppressWarnings("unchecked")
    private static <T> T cast(Object entry) {
        return (T) entry;
    }
}
