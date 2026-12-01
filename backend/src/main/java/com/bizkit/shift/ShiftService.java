package com.bizkit.shift;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.error.ApiException;
import com.bizkit.common.error.ErrorCodes;
import com.bizkit.common.model.CategoryTotal;
import com.bizkit.common.model.ReportRow;
import com.bizkit.common.model.Shift;
import com.bizkit.common.model.SortTiming;
import com.bizkit.shift.ShiftDtos.ShiftReportResponse;
import com.bizkit.shift.ShiftRepository.SoldLine;
import com.bizkit.sorting.ReportComparators;
import com.bizkit.sorting.SortAlgorithm;
import com.bizkit.sorting.SortComparator;
import com.bizkit.sorting.SortTimer;
import org.springframework.stereotype.Service;

@Service
public class ShiftService {

    private final ShiftRepository repository;
    private final CategoryTotalsSource categoryTotalsSource;

    public ShiftService(ShiftRepository repository, CategoryTotalsSource categoryTotalsSource) {
        this.repository = repository;
        this.categoryTotalsSource = categoryTotalsSource;
    }

    // GET /shifts/{shiftId}/report

    public ShiftReportResponse report(int shiftId, String sortByParam, String algorithmParam) {
        Shift shift = requireShift(shiftId);

        String sortBy = sortByParam != null ? sortByParam : "quantity";
        String algorithm = algorithmParam != null ? algorithmParam : "merge";

        SortComparator<ReportRow> comparator;
        try {
            comparator = ReportComparators.forKey(sortBy);
        } catch (IllegalArgumentException e) {
            throw ApiException.validationFailed("sortBy must be 'quantity' or 'revenue', was '" + sortBy + "'.");
        }

        SortAlgorithm sorter;
        try {
            sorter = SortAlgorithm.forName(algorithm);
        } catch (IllegalArgumentException e) {
            throw ApiException.validationFailed("algorithm must be 'merge' or 'insertion', was '" + algorithm + "'.");
        }

        ListInterface<SoldLine> soldLines = repository.soldLinesForShift(shiftId);
        RowsResult result = buildRows(soldLines);

        // Sort in place, then assign ranks 1..n.
        sorter.sort(result.rows(), comparator);
        for (int i = 0; i < result.rows().size(); i++) {
            result.rows().set(i, result.rows().get(i).withRank(i + 1));
        }

        ListInterface<CategoryTotal> totals = categoryTotalsSource.categoryTotals(result.rows());

        ReportRow[] rowsArr = new ReportRow[result.rows().size()];
        for (int i = 0; i < result.rows().size(); i++) {
            rowsArr[i] = result.rows().get(i);
        }
        CategoryTotal[] totalsArr = new CategoryTotal[totals.size()];
        for (int i = 0; i < totals.size(); i++) {
            totalsArr[i] = totals.get(i);
        }

        return new ShiftReportResponse(
                shift.getShiftId(), shift.getShiftName(), shift.getStatus(),
                sortBy, algorithm, result.paidCheckCount(), result.paidTotalCents(),
                rowsArr, totalsArr);
    }

    // GET /shifts/{shiftId}/sort-timing

    public SortTiming[] sortTiming(int shiftId, String sizesParam) {
        requireShift(shiftId);

        int[] sizes = parseSizes(sizesParam);

        ListInterface<SoldLine> soldLines = repository.soldLinesForShift(shiftId);
        ListInterface<ReportRow> realRows = buildRows(soldLines).rows();

        // Sort by quantity is the default; timing uses copies so the original is untouched.
        SortComparator<ReportRow> comparator = ReportComparators.forKey("quantity");
        ListInterface<SortTiming> timings = new SortTimer().compare(realRows, sizes, comparator);

        SortTiming[] result = new SortTiming[timings.size()];
        for (int i = 0; i < timings.size(); i++) {
            result[i] = timings.get(i);
        }
        return result;
    }

    // helpers

    // 404 if the shift doesn't exist.
    private Shift requireShift(int shiftId) {
        Shift shift = repository.findShift(shiftId);
        if (shift == null) {
            throw ApiException.notFound(ErrorCodes.SHIFT_NOT_FOUND, "Shift " + shiftId + " does not exist.");
        }
        return shift;
    }

    
    private RowsResult buildRows(ListInterface<SoldLine> soldLines) {
        // Per-orderItem accumulator: parallel lists track the five values per line.
        // [orderItemId, menuItemId, quantity, unitPriceCents, addOnSumCents]
        ListInterface<int[]> itemAcc = new ArrayBasedList<>();
        ListInterface<String> itemNames = new ArrayBasedList<>();

        // Plain array for distinct checkIds (max distinct = number of sold lines).
        int[] seenCheckIds = new int[soldLines.size() > 0 ? soldLines.size() : 1];
        int seenCount = 0;

        for (int i = 0; i < soldLines.size(); i++) {
            SoldLine line = soldLines.get(i);

            // Count distinct checkIds.
            boolean checkSeen = false;
            for (int j = 0; j < seenCount; j++) {
                if (seenCheckIds[j] == line.checkId()) {
                    checkSeen = true;
                    break;
                }
            }
            if (!checkSeen) {
                seenCheckIds[seenCount++] = line.checkId();
            }

            // Find or create per-orderItem accumulator entry.
            int idx = -1;
            for (int j = 0; j < itemAcc.size(); j++) {
                if (itemAcc.get(j)[0] == line.orderItemId()) {
                    idx = j;
                    break;
                }
            }
            if (idx >= 0) {
                // Accumulate this add-on's price into the existing entry.
                itemAcc.get(idx)[4] += line.addOnPriceCents();
            } else {
                itemAcc.add(new int[]{
                        line.orderItemId(), line.menuItemId(),
                        line.quantity(), line.unitPriceCents(), line.addOnPriceCents()
                });
                itemNames.add(line.name());
            }
        }

        // Aggregate per menuItemId: revenue = (unitPrice + sumAddOns) × quantity.
        ListInterface<ReportRow> rows = new ArrayBasedList<>();
        int paidTotalCents = 0;

        for (int i = 0; i < itemAcc.size(); i++) {
            int[] entry = itemAcc.get(i);
            int menuItemId  = entry[1];
            int qty          = entry[2];
            int lineCents    = (entry[3] + entry[4]) * qty;
            String name      = itemNames.get(i);
            paidTotalCents  += lineCents;

            // Linear search for an existing row for this menuItemId.
            int rowIdx = -1;
            for (int j = 0; j < rows.size(); j++) {
                if (rows.get(j).menuItemId() == menuItemId) {
                    rowIdx = j;
                    break;
                }
            }
            if (rowIdx >= 0) {
                ReportRow r = rows.get(rowIdx);
                rows.set(rowIdx, ReportRow.unranked(
                        r.menuItemId(), r.name(),
                        r.quantity() + qty, r.revenueCents() + lineCents));
            } else {
                rows.add(ReportRow.unranked(menuItemId, name, qty, lineCents));
            }
        }

        return new RowsResult(rows, seenCount, paidTotalCents);
    }

    // Parses the comma-separated sizes string, defaulting to SortTimer.DEFAULT_SIZES.
    // Each size must be 1..SortTimer.MAX_SIZE; anything else throws 400.
    private static int[] parseSizes(String sizesParam) {
        if (sizesParam == null || sizesParam.isBlank()) {
            return SortTimer.DEFAULT_SIZES;
        }
        String[] parts = sizesParam.split(",");
        int[] sizes = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i].trim();
            int size;
            try {
                size = Integer.parseInt(part);
            } catch (NumberFormatException e) {
                throw ApiException.validationFailed(
                        "sizes must be a comma-separated list of integers, got '" + part + "'.");
            }
            if (size < 1 || size > SortTimer.MAX_SIZE) {
                throw ApiException.validationFailed(
                        "each size must be between 1 and " + SortTimer.MAX_SIZE + ", was " + size + ".");
            }
            sizes[i] = size;
        }
        return sizes;
    }

    // Holds aggregated rows plus the two header fields computed in the same pass.
    private record RowsResult(ListInterface<ReportRow> rows, int paidCheckCount, int paidTotalCents) {
    }
}
