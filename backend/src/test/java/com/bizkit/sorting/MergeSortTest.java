package com.bizkit.sorting;

class MergeSortTest extends SortAlgorithmContractTest {

    @Override
    SortAlgorithm algorithm() {
        return new MergeSort();
    }
}
