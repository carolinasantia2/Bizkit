package com.bizkit.sorting;

// negative if a goes before b, positive if after, 0 if they tie.

@FunctionalInterface
public interface SortComparator<T> {

    int compare(T a, T b);
}
