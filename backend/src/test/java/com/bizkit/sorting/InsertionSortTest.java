package com.bizkit.sorting;

class InsertionSortTest extends SortAlgorithmContractTest {

    @Override
    SortAlgorithm algorithm() {
        return new InsertionSort();
    }
}
