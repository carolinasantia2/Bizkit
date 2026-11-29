package com.bizkit.sorting;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.ReportRow;
import com.bizkit.common.model.SortTiming;

import java.util.Random;

// Times both sorting algorithms on report rows of several sizes, for the
// efficiency comparison (GET /shifts/{shiftId}/sort-timing).
//
// - each size uses the same fixed seeds for both algorithms
// - every run sorts a fresh copy, so no algorithm ever gets pre-sorted input
// - warm-up run for both algorithms sort a mid-sized list a few times before
//   anything is measured and each data set gets one untimed run for the JIT
//   compiler to be optimised.
// - 5 timed runs, and we report the median, which ignores one-off slow runs

public final class SortTimer {

    public static final int[] DEFAULT_SIZES = {100, 1000, 10000};
    public static final int MAX_SIZE = 20000;
    public static final long SEED = 6205L;
    static final int TIMED_RUNS = 5;
    static final int WARM_UP_ROUNDS = 3;
    static final int WARM_UP_SIZE = 2000;

    private final SortAlgorithm[] algorithms;

    public SortTimer() {
        this(new SortAlgorithm[] {new InsertionSort(), new MergeSort()});
    }

    SortTimer(SortAlgorithm[] algorithms) {
        if (algorithms == null || algorithms.length == 0) {
            throw new IllegalArgumentException("at least one algorithm is required.");
        }
        this.algorithms = algorithms;
    }

    // Times every algorithm on each data set: the real rows first (if given), then
    // one generated list per each size with smallest first. Same order as the API response.
    
    public ListInterface<SortTiming> compare(ListInterface<ReportRow> realRows, int[] sizes,
                                             SortComparator<ReportRow> comparator) {
        if (sizes == null || comparator == null) {
            throw new IllegalArgumentException("sizes and comparator are required.");
        }
        int[] sorted = sortedSizes(sizes);
        warmUp(comparator);
        ListInterface<SortTiming> results = new ArrayBasedList<>();
        if (realRows != null) {
            timeAll(realRows, comparator, results);
        }
        for (int size : sorted) {
            timeAll(generateRows(size, SEED), comparator, results);
        }
        return results;
    }

    // Median time measured in microseconds for one algorithm on one data set.
    public int medianMicros(SortAlgorithm algorithm, ListInterface<ReportRow> rows,
                            SortComparator<ReportRow> comparator) {
        algorithm.sort(copyOf(rows), comparator);   // warm-up, not timed
        long[] runs = new long[TIMED_RUNS];
        for (int r = 0; r < TIMED_RUNS; r++) {
            ListInterface<ReportRow> copy = copyOf(rows);
            long start = System.nanoTime();
            algorithm.sort(copy, comparator);
            runs[r] = System.nanoTime() - start;
        }
        return (int) Math.round(median(runs) / 1000.0);
    }

    // Report rows that look like a real shift with names, a few sales each and prices
    public static ListInterface<ReportRow> generateRows(int size, long seed) {
        if (size < 0) {
            throw new IllegalArgumentException("size can't be negative, was " + size);
        }
        // Same seed, same rows, every run, so both sorts get identical data.
        Random random = new Random(seed);
        ListInterface<ReportRow> rows = new ArrayBasedList<>(Math.max(size, 1));
        for (int i = 0; i < size; i++) {
            int quantity = 1 + random.nextInt(50);
            int priceCents = 100 + random.nextInt(2901);
            rows.add(ReportRow.unranked(i + 1, "Item " + (i + 1), quantity, quantity * priceCents));
        }
        return rows;
    }

    // A new list with the same rows, so sorting it leaves the original alone.
    public static ListInterface<ReportRow> copyOf(ListInterface<ReportRow> rows) {
        ListInterface<ReportRow> copy = new ArrayBasedList<>(Math.max(rows.size(), 1));
        for (int i = 0; i < rows.size(); i++) {
            copy.add(rows.get(i));
        }
        return copy;
    }

    // warm up runs for JVM to interpret and be ready
    private void warmUp(SortComparator<ReportRow> comparator) {
        ListInterface<ReportRow> data = generateRows(WARM_UP_SIZE, SEED + 1);
        for (int round = 0; round < WARM_UP_ROUNDS; round++) {
            for (SortAlgorithm algorithm : algorithms) {
                algorithm.sort(copyOf(data), comparator);
            }
        }
    }

    private void timeAll(ListInterface<ReportRow> rows, SortComparator<ReportRow> comparator,
                         ListInterface<SortTiming> results) {
        for (SortAlgorithm algorithm : algorithms) {
            int micros = medianMicros(algorithm, rows, comparator);
            results.add(new SortTiming(algorithm.name(), rows.size(), micros));
        }
    }

    // Checks the sizes from 1 to MAX_SIZE and returns a sorted copy with smallest first.
    // Uses insertion sort on the plain array since there are only a few sizes.
    private static int[] sortedSizes(int[] sizes) {
        int[] copy = new int[sizes.length];
        for (int i = 0; i < sizes.length; i++) {
            if (sizes[i] < 1 || sizes[i] > MAX_SIZE) {
                throw new IllegalArgumentException("each size must be 1 to " + MAX_SIZE + ", was " + sizes[i]);
            }
            copy[i] = sizes[i];
        }
        for (int i = 1; i < copy.length; i++) {
            int current = copy[i];
            int j = i - 1;
            while (j >= 0 && copy[j] > current) {
                copy[j + 1] = copy[j];
                j--;
            }
            copy[j + 1] = current;
        }
        return copy;
    }

    // Median of the runs. Sorts a copy so the array.
    private static double median(long[] runs) {
        long[] copy = new long[runs.length];
        for (int i = 0; i < runs.length; i++) {
            copy[i] = runs[i];
        }
        for (int i = 1; i < copy.length; i++) {
            long current = copy[i];
            int j = i - 1;
            while (j >= 0 && copy[j] > current) {
                copy[j + 1] = copy[j];
                j--;
            }
            copy[j + 1] = current;
        }
        int middle = copy.length / 2;
        if (copy.length % 2 == 1) {
            return copy[middle];
        }
        return (copy[middle - 1] + copy[middle]) / 2.0;
    }

    
    public static void main(String[] args) {
        SortTimer timer = new SortTimer();
        int[] sizes = {100, 1000, 10000, 20000};
        for (String key : new String[] {"quantity", "revenue"}) {
            ListInterface<SortTiming> results = timer.compare(null, sizes, ReportComparators.forKey(key));
            System.out.println();
            System.out.println("Sorted by " + key + ", median of " + TIMED_RUNS + " runs [times in microseconds]");
            System.out.printf("%8s %12s %10s %8s%n", "Rows", "Insertion", "Merge", "Ratio");
            for (int i = 0; i + 1 < results.size(); i += 2) {
                SortTiming insertion = results.get(i);
                SortTiming merge = results.get(i + 1);
                String ratio = merge.elapsedMicros() == 0 ? "-"
                        : String.format("%.1f", (double) insertion.elapsedMicros() / merge.elapsedMicros());
                System.out.printf("%8d %12d %10d %8s%n",
                        insertion.itemCount(), insertion.elapsedMicros(), merge.elapsedMicros(), ratio);
            }
        }
    }
}
