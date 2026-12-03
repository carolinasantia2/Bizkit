package com.bizkit.shift;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.api.ApiShapes.CheckResponse;
import com.bizkit.common.api.ResponseMapper;
import com.bizkit.common.error.ApiException;
import com.bizkit.common.error.ErrorCodes;
import com.bizkit.common.model.CategoryTotal;
import com.bizkit.common.model.ReportRow;
import com.bizkit.common.model.Shift;
import com.bizkit.common.model.SortTiming;
import com.bizkit.floor.FloorDtos;
import com.bizkit.floor.FloorService;
import com.bizkit.shift.ShiftDtos.ShiftCloseRequest;
import com.bizkit.shift.ShiftDtos.ShiftCloseResponse;
import com.bizkit.shift.ShiftDtos.ShiftReportResponse;
import com.bizkit.shift.ShiftDtos.ShiftSummaryResponse;
import com.bizkit.shift.ShiftRepository.SoldLine;
import com.bizkit.sorting.ReportComparators;
import com.bizkit.sorting.SortAlgorithm;
import com.bizkit.sorting.SortComparator;
import com.bizkit.sorting.SortTimer;
import com.bizkit.undo.UndoManagerInterface;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
public class ShiftService {

    private final ShiftRepository repository;
    private final CategoryTotalsSource categoryTotalsSource;
    private final FloorService floor;
    private final UndoManagerInterface undoManager;

    public ShiftService(ShiftRepository repository, CategoryTotalsSource categoryTotalsSource,
                        FloorService floor, UndoManagerInterface undoManager) {
        this.repository = repository;
        this.categoryTotalsSource = categoryTotalsSource;
        this.floor = floor;
        this.undoManager = undoManager;
    }

    // ======================================================================
    // GET /shifts/current/summary
    // ======================================================================

    public ShiftSummaryResponse summary() {
        Shift shift = repository.findCurrentShift();
        if (shift == null) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR,
                    "No open shift found.");
        }
        ListInterface<SoldLine> soldLines = repository.soldLinesForShift(shift.getShiftId());
        RowsResult result = buildRows(soldLines);
        CheckResponse[] openChecks = collectOpenChecks();
        return new ShiftSummaryResponse(
                shift.getShiftId(), shift.getShiftName(), shift.getStatus(),
                result.paidCheckCount(), result.paidTotalCents(), openChecks);
    }

    // ======================================================================
    // POST /shifts/current/close
    // ======================================================================

    public ShiftCloseResponse close(ShiftCloseRequest request) {
        if (request == null) {
            throw ApiException.validationFailed("Request body is required.");
        }
        String nextShiftName = request.nextShiftName();
        if (nextShiftName == null || nextShiftName.isBlank()) {
            throw ApiException.validationFailed("nextShiftName is required.");
        }
        if (!repository.employeeExists(request.employeeId())) {
            throw ApiException.notFound(ErrorCodes.EMPLOYEE_NOT_FOUND,
                    "Employee " + request.employeeId() + " does not exist.");
        }
        Shift shift = repository.findCurrentShift();
        if (shift == null) {
            throw ApiException.conflict(ErrorCodes.SHIFT_ALREADY_CLOSED, "There is no open shift to close.");
        }
        CheckResponse[] openChecks = collectOpenChecks();
        if (openChecks.length > 0 && !request.carryOver()) {
            throw ApiException.conflict(ErrorCodes.OPEN_CHECKS_REMAIN,
                    "The shift has " + openChecks.length + " open check"
                    + (openChecks.length == 1 ? "" : "s")
                    + ". Set carryOver to true to carry them over.");
        }

        int employeeId = request.employeeId();

        // Demo data can be dated ahead of the real clock; use the latest safe close time
        // so CK_SHIFT_closedAt_after_openedAt and any paidAt ordering are never violated.
        LocalDateTime closeTime = LocalDateTime.now().withNano(0);
        LocalDateTime openedAtPlusOne = shift.getOpenedAt().plusMinutes(1);
        if (openedAtPlusOne.isAfter(closeTime)) {
            closeTime = openedAtPlusOne;
        }
        ListInterface<LocalDateTime> paidAts = repository.paidAtForShift(shift.getShiftId());
        for (int i = 0; i < paidAts.size(); i++) {
            LocalDateTime candidate = paidAts.get(i).plusMinutes(1);
            if (candidate.isAfter(closeTime)) {
                closeTime = candidate;
            }
        }
        LocalDate closeDate = closeTime.toLocalDate();

        // Build the carried-check ID array before the transaction (checks stay on the floor).
        int[] carriedIds = new int[openChecks.length];
        for (int i = 0; i < openChecks.length; i++) {
            carriedIds[i] = openChecks[i].checkId();
        }

        // Close + carryover rows + new shift all in one transaction.
        final LocalDateTime finalCloseTime = closeTime;
        int[] nextShiftIdHolder = { 0 };
        repository.inTransaction(() -> {
            for (CheckResponse check : openChecks) {
                repository.insertCarryover(shift.getShiftId(), check.checkId(), employeeId, finalCloseTime);
            }
            repository.closeShift(shift.getShiftId(), employeeId, finalCloseTime);
            nextShiftIdHolder[0] = repository.insertShift(nextShiftName, closeDate, finalCloseTime);
            return null;
        });

        // Not undoable: clear the stack so the new shift starts clean.
        undoManager.clear();

        int n = openChecks.length;
        String message = shift.getShiftName() + " closed."
                + (n > 0 ? " " + n + " open check" + (n == 1 ? "" : "s")
                        + " carried over to " + nextShiftName + "." : "");

        return new ShiftCloseResponse(
                shift.getShiftId(), nextShiftIdHolder[0], carriedIds,
                openChecks, new int[0], ResponseMapper.undoState(undoManager), message);
    }

    // ======================================================================
    // GET /shifts/{shiftId}/report
    // ======================================================================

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

    // ======================================================================
    // GET /shifts/{shiftId}/sort-timing
    // ======================================================================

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

    // ======================================================================
    // helpers
    // ======================================================================

    // Collects all open checks in table-number order, then by label (Check 1, Check 2…),
    // by iterating the tables List and each table's checks via FloorService.
    private CheckResponse[] collectOpenChecks() {
        FloorDtos.TableSummary[] tables = floor.getTables();
        int total = 0;
        for (FloorDtos.TableSummary table : tables) {
            total += table.openCheckCount();
        }
        CheckResponse[] result = new CheckResponse[total];
        int idx = 0;
        for (FloorDtos.TableSummary table : tables) {
            for (CheckResponse check : floor.getChecks(table.tableId())) {
                result[idx++] = check;
            }
        }
        return result;
    }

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
