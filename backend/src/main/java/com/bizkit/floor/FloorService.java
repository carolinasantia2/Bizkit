package com.bizkit.floor;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.api.ApiShapes.ChangeResult;
import com.bizkit.common.api.ApiShapes.CheckResponse;
import com.bizkit.common.api.ResponseMapper;
import com.bizkit.common.error.ApiException;
import com.bizkit.common.error.ErrorCodes;
import com.bizkit.common.model.CardPayment;
import com.bizkit.common.model.CashPayment;
import com.bizkit.common.model.Check;
import com.bizkit.common.model.CheckStatus;
import com.bizkit.common.model.Course;
import com.bizkit.common.model.DiningTable;
import com.bizkit.common.model.OrderItem;
import com.bizkit.common.model.Payment;
import com.bizkit.floor.FloorDtos.MoveTableResponse;
import com.bizkit.floor.FloorDtos.PaymentInfo;
import com.bizkit.floor.FloorDtos.PaymentRequest;
import com.bizkit.floor.FloorDtos.PaymentResponse;
import com.bizkit.floor.FloorDtos.PaymentWarning;
import com.bizkit.floor.FloorDtos.TableSummary;
import com.bizkit.undo.ItemMove;
import com.bizkit.undo.UndoAction;
import com.bizkit.undo.UndoManagerInterface;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Scenario 2, "Fix it on the floor": the course move, moving items to another
 * table with the auto-merge rules, splitting and paying, plus the floor side of
 * Undo. Everything runs on our List ADT: the floor is a List of tables, each
 * with a List of open checks, each with a List of courses holding a List of items.
 *
 * <p>The floor is loaded from the database on first use and kept in memory.
 * Every change is made in memory and saved in one transaction; if saving
 * fails, the floor is reloaded from the database so the two never disagree.
 * One request runs at a time (synchronized), since the floor is shared.
 *
 * <p>Each endpoint checks, in this order: bad input (400), then anything not
 * found (404), then the check's state (409), then whether the change makes
 * sense (400).
 */
@Service
public class FloorService {

    private final FloorRepository repository;
    private final UndoManagerInterface undoManager;
    private final Clock clock;

    private ListInterface<Course> courses;
    private ListInterface<DiningTable> tables;
    /** Checks emptied and closed by a move while the app runs, so Undo can reopen them. */
    private final ListInterface<Check> closedChecks = new ArrayBasedList<>();

    @Autowired
    public FloorService(FloorRepository repository, UndoManagerInterface undoManager) {
        this(repository, undoManager, Clock.systemDefaultZone());
    }

    /** For tests, which fix the clock. */
    FloorService(FloorRepository repository, UndoManagerInterface undoManager, Clock clock) {
        this.repository = repository;
        this.undoManager = undoManager;
        this.clock = clock;
    }

    // ======================================================================
    // GET /tables and GET /tables/{tableId}/checks
    // ======================================================================

    /** Every table in table-number order, with its open-check count and total. */
    public synchronized TableSummary[] getTables() {
        ensureLoaded();
        TableSummary[] result = new TableSummary[tables.size()];
        int i = 0;
        for (DiningTable table : tables) {
            result[i++] = new TableSummary(table.getTableId(), table.getTableNumber(), table.getAreaName(),
                    table.getOpenCheckCount(), table.getOpenTotalCents());
        }
        return result;
    }

    /** The open checks on one table, in label order. */
    public synchronized CheckResponse[] getChecks(int tableId) {
        ensureLoaded();
        DiningTable table = findTable(tableId);
        if (table == null) {
            throw ApiException.notFound(ErrorCodes.TABLE_NOT_FOUND, "Table " + tableId + " does not exist.");
        }
        CheckResponse[] result = new CheckResponse[table.getOpenCheckCount()];
        int i = 0;
        for (Check check : table.getOpenChecks()) {
            result[i++] = toResponse(check);
        }
        return result;
    }

    // ======================================================================
    // POST /checks/{checkId}/items/move-course
    // ======================================================================

    public synchronized ChangeResult moveCourse(int checkId, int[] orderItemIds, Integer targetCourseId) {
        ensureLoaded();
        requireItemIds(orderItemIds);
        if (targetCourseId == null) {
            throw ApiException.validationFailed("targetCourseId is required.");
        }
        Check check = requireChangeableCheck(checkId, true);
        Course target = check.getCourse(targetCourseId);
        if (target == null) {
            throw ApiException.validationFailed("Course " + targetCourseId + " does not exist.");
        }
        for (int id : orderItemIds) {
            if (check.findItem(id) == null) {
                throw ApiException.notFound(ErrorCodes.ITEM_NOT_FOUND, "Item " + id + " isn't on check " + checkId + ".");
            }
        }

        // Record each selected item's course and position while iterating, in
        // course order and then position order. Items already in the target
        // course stay where they are.
        Pick[] picks = pickItems(check, orderItemIds, target.getCourseId());
        if (picks.length == 0) {
            throw ApiException.validationFailed("Every selected item is already in " + target.getCourseName() + ".");
        }
        LocalDateTime at = now(check);
        ItemMove[] moves = new ItemMove[picks.length];
        for (int i = 0; i < picks.length; i++) {
            Pick pick = picks[i];
            moves[i] = ItemMove.moved(pick.item.getOrderItemId(), checkId, pick.courseId, pick.position,
                    checkId, target.getCourseId(), pick.item.getMovedFrom());
        }

        change(() -> {
            removeHighestFirst(check, picks);
            for (Pick pick : picks) {
                pick.item.moveTo(checkId, target.getCourseId());
                target.addItem(pick.item);
            }
            saveAllCourses(check);
            for (Pick pick : picks) {
                repository.insertTransfer(pick.item.getOrderItemId(), checkId, checkId, pick.courseId,
                        target.getCourseId(), check.getServerId(), at);
            }
            return null;
        });

        String label = "Moved " + items(picks.length) + " to " + target.getCourseName();
        undoManager.push(UndoAction.moveCourse(label, moves));
        return changeResult(new Check[] { check }, new int[0], label);
    }

    // ======================================================================
    // POST /items/move-table
    // ======================================================================

    public synchronized MoveTableResponse moveTable(int[] orderItemIds, Integer targetTableId, Integer targetCheckId) {
        ensureLoaded();
        requireItemIds(orderItemIds);
        if (targetTableId == null) {
            throw ApiException.validationFailed("targetTableId is required.");
        }

        // Every item must exist and be on the same open check.
        Check source = null;
        for (int id : orderItemIds) {
            Check onCheck = findCheckWithItem(id);
            if (onCheck == null) {
                int checkId = repository.findItemCheckId(id);
                if (checkId == 0) {
                    throw ApiException.notFound(ErrorCodes.ITEM_NOT_FOUND, "Item " + id + " does not exist.");
                }
                requireChangeableCheck(checkId, true); // throws: the item's check is paid or closed
                throw ApiException.notFound(ErrorCodes.ITEM_NOT_FOUND, "Item " + id + " isn't on an open check.");
            }
            if (source == null) {
                source = onCheck;
            } else if (onCheck != source) {
                throw ApiException.validationFailed("The selected items are on more than one check.");
            }
        }
        DiningTable target = findTable(targetTableId);
        if (target == null) {
            throw ApiException.notFound(ErrorCodes.TABLE_NOT_FOUND, "Table " + targetTableId + " does not exist.");
        }
        requireNoPayment(source);
        DiningTable sourceTable = findTable(source.getTableId());
        if (sourceTable == target) {
            throw ApiException.validationFailed("The items are already on Table " + target.getTableNumber() + ".");
        }

        // The auto-merge rules.
        Check targetCheck;
        boolean newCheck;
        if (targetCheckId == null) {
            int open = target.getOpenCheckCount();
            if (open == 0) {
                newCheck = true;
                targetCheck = null;
            } else if (open == 1) {
                newCheck = false;
                targetCheck = target.getOpenChecks().get(0);
            } else {
                // Several checks: nothing moves; the screen asks which one.
                CheckResponse[] options = new CheckResponse[open];
                int i = 0;
                for (Check option : target.getOpenChecks()) {
                    options[i++] = toResponse(option);
                }
                return new MoveTableResponse("CHOOSE_CHECK", options, new CheckResponse[0], new int[0],
                        ResponseMapper.undoState(undoManager),
                        "Table " + target.getTableNumber() + " has " + open + " checks. Choose one.");
            }
        } else if (targetCheckId == -1) {
            newCheck = true;
            targetCheck = null;
        } else {
            targetCheck = target.getCheck(targetCheckId);
            if (targetCheck == null) {
                throw ApiException.validationFailed("Check " + targetCheckId + " isn't an open check on Table "
                        + target.getTableNumber() + ".");
            }
            newCheck = false;
        }

        Check from = source;
        Pick[] picks = pickItems(from, orderItemIds, -1);
        boolean emptiesSource = picks.length == from.getItemCount();
        LocalDateTime at = targetCheck == null ? now(from) : now(from, targetCheck);
        String tag = (newCheck ? "Moved from Table " : "Merged from Table ") + sourceTable.getTableNumber();
        String[] previousTags = previousTags(picks);
        boolean manyOnTarget = target.getOpenCheckCount() > 1;

        Check to = change(() -> {
            Check destination = newCheck ? openNewCheck(target, from, from.getGuestCount(), at) : targetCheck;
            moveItems(from, destination, picks, tag, at);
            if (emptiesSource) {
                from.close(at);
                repository.updateCheckStatus(from);
                sourceTable.removeCheck(from.getCheckId());
                closedChecks.add(from);
            }
            return destination;
        });

        ItemMove[] moves = itemMoves(picks, from.getCheckId(), to.getCheckId(), previousTags);
        String label;
        String message;
        if (newCheck) {
            label = "Moved " + items(picks.length) + " to Table " + target.getTableNumber();
            message = "Moved " + items(picks.length) + " to a new check on Table " + target.getTableNumber();
        } else {
            label = "Merged " + items(picks.length);
            message = "Merged " + items(picks.length) + " into Table " + target.getTableNumber() + "'s "
                    + (manyOnTarget ? target.getCheckLabel(to.getCheckId()) : "check");
        }
        undoManager.push(UndoAction.moveTable(label, moves,
                newCheck ? to.getCheckId() : UndoAction.NONE,
                emptiesSource ? from.getCheckId() : UndoAction.NONE));

        Check[] touched = emptiesSource ? new Check[] { to } : new Check[] { from, to };
        int[] removed = emptiesSource ? new int[] { from.getCheckId() } : new int[0];
        ChangeResult result = changeResult(touched, removed, message);
        return new MoveTableResponse(newCheck ? "NEW_CHECK" : "MERGED", new CheckResponse[0],
                result.checks(), result.removedCheckIds(), result.undo(), result.message());
    }

    // ======================================================================
    // POST /checks/{checkId}/split
    // ======================================================================

    public synchronized ChangeResult split(int checkId, int[] orderItemIds) {
        ensureLoaded();
        requireItemIds(orderItemIds);
        Check check = requireChangeableCheck(checkId, true);
        for (int id : orderItemIds) {
            if (check.findItem(id) == null) {
                throw ApiException.notFound(ErrorCodes.ITEM_NOT_FOUND, "Item " + id + " isn't on check " + checkId + ".");
            }
        }
        DiningTable table = findTable(check.getTableId());
        String sourceLabel = table.getCheckLabel(checkId);
        if (orderItemIds.length == check.getItemCount()) {
            throw ApiException.validationFailed("Splitting every item would leave " + sourceLabel + " empty.");
        }

        Pick[] picks = pickItems(check, orderItemIds, -1);
        LocalDateTime at = now(check);
        String[] previousTags = previousTags(picks);

        Check created = change(() -> {
            Check newCheck = openNewCheck(table, check, 1, at);
            moveItems(check, newCheck, picks, "Split from " + sourceLabel, at);
            return newCheck;
        });

        String label = "Split " + items(picks.length);
        undoManager.push(UndoAction.split(label, itemMoves(picks, checkId, created.getCheckId(), previousTags),
                created.getCheckId()));
        return changeResult(new Check[] { check, created }, new int[0],
                "Split " + items(picks.length) + " into " + table.getCheckLabel(created.getCheckId()));
    }

    // ======================================================================
    // POST /checks/{checkId}/payments
    // ======================================================================

    public synchronized PaymentResponse pay(int checkId, PaymentRequest request) {
        ensureLoaded();
        if (request == null) {
            throw ApiException.validationFailed("The request body is required.");
        }
        Check check = requireChangeableCheck(checkId, false);
        DiningTable table = findTable(check.getTableId());
        String label = table.getCheckLabel(checkId);

        String type = request.paymentType();
        Integer amount = request.amountCents();
        int tip = request.tipCents() == null ? 0 : request.tipCents();
        if (type == null || !(type.equals("CARD") || type.equals("CASH") || type.equals("OTHER"))) {
            throw ApiException.validationFailed("paymentType must be CARD, CASH or OTHER.");
        }
        if (amount == null || amount <= 0) {
            throw ApiException.validationFailed("amountCents must be more than 0.");
        }
        if (amount > check.getBalanceCents()) {
            throw ApiException.validationFailed("amountCents (" + amount + ") is more than the balance of "
                    + check.getBalanceCents() + ".");
        }
        if (tip < 0) {
            throw ApiException.validationFailed("tipCents can't be negative.");
        }
        LocalDateTime at = now(check);
        int shiftId = repository.currentShiftId();
        Payment payment;
        try {
            payment = switch (type) {
                case "CARD" -> {
                    if (request.cardLastFour() == null || request.authCode() == null) {
                        throw ApiException.validationFailed("cardLastFour and authCode are required for CARD.");
                    }
                    yield new CardPayment(0, checkId, shiftId, check.getServerId(), amount, tip, at,
                            request.cardLastFour(), request.authCode());
                }
                case "CASH" -> {
                    if (request.amountTenderedCents() == null) {
                        throw ApiException.validationFailed("amountTenderedCents is required for CASH.");
                    }
                    yield new CashPayment(0, checkId, shiftId, check.getServerId(), amount, tip, at,
                            request.amountTenderedCents());
                }
                default -> new Payment(0, checkId, shiftId, check.getServerId(), amount, tip, at);
            };
        } catch (IllegalArgumentException e) {
            throw ApiException.validationFailed(e.getMessage());
        }

        boolean paidInFull = change(() -> {
            payment.assignId(repository.insertPayment(payment));
            check.addPayment(payment);
            if (check.getBalanceCents() == 0) {
                check.markPaid(at);
                repository.updateCheckStatus(check);
                table.removeCheck(checkId);
                return true;
            }
            return false;
        });

        int changeDue = payment instanceof CashPayment cash ? cash.getChangeDueCents() : 0;
        PaymentInfo info = new PaymentInfo(payment.getPaymentId(), type, amount, tip, changeDue, check.getBalanceCents());
        PaymentWarning warning = null;
        if (paidInFull && table.getOpenCheckCount() > 0) {
            int open = table.getOpenCheckCount();
            warning = new PaymentWarning("OTHER_OPEN_CHECKS", open,
                    "Table " + table.getTableNumber() + " still has " + open + " open check" + (open == 1 ? "." : "s."));
        }
        String message = paidInFull
                ? label + " paid"
                : "Paid " + dollars(amount) + " on " + label + ". " + dollars(check.getBalanceCents()) + " still due.";
        CheckResponse response = ResponseMapper.toCheck(check, label, table.getTableNumber());
        return new PaymentResponse(info, warning, new CheckResponse[] { response }, new int[0],
                ResponseMapper.undoState(undoManager), message);
    }

    // ======================================================================
    // Undo: the floor's side (MOVE_COURSE, MOVE_TABLE, SPLIT)
    // ======================================================================

    /**
     * True if every item in the entry is still where the action left it, so the
     * entry can be undone. For ADD_ITEM, the item must still be on the check and
     * course it was added to. OPEN_CHECK and REMOVE_ITEM have nothing to check.
     * The undo endpoints (#16) call this to decide whether an entry is blocked.
     */
    public synchronized boolean isWhereLeft(UndoAction action) {
        ensureLoaded();
        ItemMove[] moves = action.getMoves();
        switch (action.getType()) {
            case OPEN_CHECK, REMOVE_ITEM:
                return true;
            case ADD_ITEM: {
                Check check = findOpenCheck(moves[0].fromCheckId());
                Course course = check == null ? null : check.getCourse(moves[0].fromCourseId());
                return course != null && course.positionOf(moves[0].orderItemId()) != -1;
            }
            default:
                break;
        }
        // Every item is on its destination check and course.
        for (ItemMove move : moves) {
            Check to = findOpenCheck(move.toCheckId());
            Course course = to == null ? null : to.getCourse(move.toCourseId());
            if (course == null || course.positionOf(move.orderItemId()) == -1) {
                return false;
            }
        }
        // A check the action created holds only the moved items, so closing it loses nothing.
        if (action.getCreatedCheckId() != UndoAction.NONE) {
            Check created = findOpenCheck(action.getCreatedCheckId());
            if (created == null || created.getItemCount() != moves.length) {
                return false;
            }
        }
        // Every source check can take the items back, at their old positions.
        ItemMove[] restore = action.movesInRestoreOrder();
        int groupStart = 0;
        for (int i = 0; i < restore.length; i++) {
            if (i > 0 && (restore[i].fromCheckId() != restore[i - 1].fromCheckId()
                    || restore[i].fromCourseId() != restore[i - 1].fromCourseId())) {
                groupStart = i;
            }
            Check from = findOpenCheck(restore[i].fromCheckId());
            if (from == null) {
                if (restore[i].fromCheckId() != action.getClosedCheckId() || findClosedCheck(action.getClosedCheckId()) == null) {
                    return false;
                }
                from = findClosedCheck(action.getClosedCheckId());
            }
            int sizeNow = from.getCourse(restore[i].fromCourseId()).getItems().size()
                    - countInCourse(restore, from.getCheckId(), restore[i].fromCourseId());
            if (restore[i].fromPosition() > sizeNow + (i - groupStart)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Reverses a MOVE_COURSE, MOVE_TABLE or SPLIT entry that the undo endpoint
     * has popped: items go back to their old check, course and position with
     * their old tag, a check the move closed is reopened, a check it created is
     * closed, and reversing ITEM_TRANSFER rows keep the history complete.
     */
    public synchronized ChangeResult revert(UndoAction action) {
        ensureLoaded();
        switch (action.getType()) {
            case MOVE_COURSE, MOVE_TABLE, SPLIT:
                break;
            default:
                throw new IllegalArgumentException(action.getType() + " is reverted by the order service.");
        }
        for (int checkId : action.getTouchedCheckIds()) {
            Check open = findOpenCheck(checkId);
            CheckStatus status = open != null ? CheckStatus.OPEN : statusOf(checkId);
            if ((open != null && open.hasPayment()) || status == CheckStatus.PAID) {
                throw ApiException.conflict(ErrorCodes.CHECK_HAS_PAYMENT,
                        "Can't undo: check " + checkId + " has a payment.");
            }
        }
        if (!isWhereLeft(action)) {
            throw ApiException.conflict(ErrorCodes.UNDO_NOT_POSSIBLE, "Can't undo: an item has moved since.");
        }

        ItemMove[] moves = action.getMoves();
        ItemMove[] restore = action.movesInRestoreOrder();
        LocalDateTime at = now();
        int createdId = action.getCreatedCheckId();

        Check[] touched = change(() -> {
            Check reopened = null;
            if (action.getClosedCheckId() != UndoAction.NONE) {
                reopened = findClosedCheck(action.getClosedCheckId());
                reopened.reopen();
                repository.updateCheckStatus(reopened);
                restoreToTable(reopened);
                removeClosed(reopened);
            }
            // Take every moved item off its current course (positions are
            // looked up again each time, so earlier removals can't shift them).
            OrderItem[] taken = new OrderItem[moves.length];
            for (int i = 0; i < moves.length; i++) {
                Course course = findOpenCheck(moves[i].toCheckId()).getCourse(moves[i].toCourseId());
                taken[i] = course.removeItem(course.positionOf(moves[i].orderItemId()));
            }
            // Put them back lowest position first, with their old tags.
            for (ItemMove move : restore) {
                OrderItem item = null;
                for (int i = 0; i < moves.length; i++) {
                    if (moves[i].orderItemId() == move.orderItemId()) {
                        item = taken[i];
                    }
                }
                Check from = findOpenCheck(move.fromCheckId());
                item.moveTo(move.fromCheckId(), move.fromCourseId());
                from.getCourse(move.fromCourseId()).addItem(move.fromPosition(), item);
                item.setMovedFrom(move.previousMovedFrom());
            }
            if (createdId != UndoAction.NONE) {
                Check created = findOpenCheck(createdId);
                created.close(now(created));
                repository.updateCheckStatus(created);
                findTable(created.getTableId()).removeCheck(createdId);
                closedChecks.add(created);
            }
            // Save every check still open, and write the reversing history rows.
            ListInterface<Check> open = new ArrayBasedList<>();
            for (int checkId : action.getTouchedCheckIds()) {
                Check check = findOpenCheck(checkId);
                if (check != null) {
                    saveAllCourses(check);
                    open.add(check);
                }
            }
            for (ItemMove move : moves) {
                Check from = findOpenCheck(move.fromCheckId());
                repository.insertTransfer(move.orderItemId(), move.toCheckId(), move.fromCheckId(),
                        move.toCourseId(), move.fromCourseId(), from.getServerId(), at);
            }
            Check[] result = new Check[open.size()];
            for (int i = 0; i < result.length; i++) {
                result[i] = open.get(i);
            }
            return result;
        });

        int[] removed = createdId != UndoAction.NONE ? new int[] { createdId } : new int[0];
        return changeResult(touched, removed, "Undid: " + action.getLabel());
    }

    // ======================================================================
    // Lookups for other services (the order service uses the same floor)
    // ======================================================================

    /** @return the open check with this ID, or null if it isn't open on any table */
    public synchronized Check findOpenCheck(int checkId) {
        ensureLoaded();
        for (DiningTable table : tables) {
            Check check = table.getCheck(checkId);
            if (check != null) {
                return check;
            }
        }
        return null;
    }

    /** @return the table with this ID, or null */
    public synchronized DiningTable findTable(int tableId) {
        ensureLoaded();
        for (DiningTable table : tables) {
            if (table.getTableId() == tableId) {
                return table;
            }
        }
        return null;
    }

    /**
     * Runs a change from another service under the floor's lock and in one
     * transaction, exactly like the floor's own changes: if saving fails, the
     * floor is reloaded from the database on the next request.
     */
    public synchronized <T> T changeFloor(FloorRepository.Work<T> work) {
        ensureLoaded();
        return change(work);
    }

    /**
     * Finds an open check another service may change, or throws the same 404
     * or 409 the floor endpoints use (not found, paid, closed, and the
     * part-paid rule when {@code blockIfPaymentExists} is true).
     */
    public synchronized Check requireOpenCheck(int checkId, boolean blockIfPaymentExists) {
        ensureLoaded();
        return requireChangeableCheck(checkId, blockIfPaymentExists);
    }

    /**
     * Opens a new, empty check on a table, with every course, in the current
     * shift, and saves it. Call it inside {@link #changeFloor}.
     */
    public synchronized Check openCheck(int tableId, int serverId, String serverName, int guestCount) {
        ensureLoaded();
        DiningTable table = findTable(tableId);
        if (table == null) {
            throw ApiException.notFound(ErrorCodes.TABLE_NOT_FOUND, "Table " + tableId + " does not exist.");
        }
        Check check = new Check(0, tableId, serverId, serverName, repository.currentShiftId(), guestCount,
                CheckStatus.OPEN, now(), null);
        for (Course course : courses) {
            check.addCourse(new Course(course.getCourseId(), course.getCourseNumber(), course.getCourseName()));
        }
        check.assignId(repository.insertCheck(check));
        table.addCheck(check);
        return check;
    }

    // ======================================================================
    // Helpers
    // ======================================================================

    /** One selected item, with the course and position it had before the action. */
    private record Pick(OrderItem item, int courseId, int position) {
    }

    private void ensureLoaded() {
        if (tables == null) {
            courses = repository.loadCourses();
            tables = repository.loadFloor(courses);
        }
    }

    /**
     * Runs the work in one transaction. If anything fails, the in-memory floor
     * may be half-changed, so it is dropped and reloaded from the database
     * (which the transaction rolled back) on the next request.
     */
    private <T> T change(FloorRepository.Work<T> work) {
        try {
            return repository.inTransaction(work);
        } catch (RuntimeException e) {
            tables = null;
            closedChecks.clear();
            throw e;
        }
    }

    /** Finds an open check the action may change, or throws the right 404 or 409. */
    private Check requireChangeableCheck(int checkId, boolean blockIfPaymentExists) {
        Check check = findOpenCheck(checkId);
        if (check == null) {
            CheckStatus status = statusOf(checkId);
            if (status == null) {
                throw ApiException.notFound(ErrorCodes.CHECK_NOT_FOUND, "Check " + checkId + " does not exist.");
            }
            if (status == CheckStatus.PAID) {
                throw ApiException.conflict(ErrorCodes.CHECK_ALREADY_PAID, "Check " + checkId + " is already paid.");
            }
            throw ApiException.conflict(ErrorCodes.CHECK_CLOSED, "Check " + checkId + " is closed.");
        }
        if (blockIfPaymentExists) {
            requireNoPayment(check);
        }
        return check;
    }

    /** The part-paid rule: no taking items off a check that has a payment. */
    private static void requireNoPayment(Check check) {
        if (check.hasPayment()) {
            throw ApiException.conflict(ErrorCodes.CHECK_HAS_PAYMENT, "This check has a payment, so items can't be "
                    + "taken off it. That needs a manager refund, which isn't part of this version.");
        }
    }

    private CheckStatus statusOf(int checkId) {
        Check closed = findClosedCheck(checkId);
        return closed != null ? closed.getStatus() : repository.findCheckStatus(checkId);
    }

    private static void requireItemIds(int[] orderItemIds) {
        if (orderItemIds == null || orderItemIds.length == 0) {
            throw ApiException.validationFailed("orderItemIds must list at least one item.");
        }
        for (int i = 0; i < orderItemIds.length; i++) {
            for (int j = 0; j < i; j++) {
                if (orderItemIds[i] == orderItemIds[j]) {
                    throw ApiException.validationFailed("Item " + orderItemIds[i] + " is listed twice.");
                }
            }
        }
    }

    /**
     * The selected items in course order, then position order, each with its
     * course and position before the action. Positions are recorded while
     * iterating, so they come out ascending within each course.
     *
     * @param skipCourseId a course whose items stay put (the target of a course move), or -1
     */
    private static Pick[] pickItems(Check check, int[] orderItemIds, int skipCourseId) {
        ListInterface<Pick> picks = new ArrayBasedList<>();
        for (Course course : check.getCourses()) {
            if (course.getCourseId() == skipCourseId) {
                continue;
            }
            int position = 0;
            for (OrderItem item : course.getItems()) {
                for (int id : orderItemIds) {
                    if (item.getOrderItemId() == id) {
                        picks.add(new Pick(item, course.getCourseId(), position));
                    }
                }
                position++;
            }
        }
        Pick[] result = new Pick[picks.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = picks.get(i);
        }
        return result;
    }

    /**
     * Removes the picked items from the highest position down. Picks are in
     * ascending order within each course, so walking them backwards removes
     * each course's highest position first and never shifts one still waiting.
     */
    private static void removeHighestFirst(Check check, Pick[] picks) {
        for (int i = picks.length - 1; i >= 0; i--) {
            check.getCourse(picks[i].courseId).removeItem(picks[i].position);
        }
    }

    /** Moves picked items to another check, keeping their course and order, and records the history. */
    private void moveItems(Check from, Check to, Pick[] picks, String tag, LocalDateTime at) {
        removeHighestFirst(from, picks);
        for (Pick pick : picks) {
            pick.item.moveTo(to.getCheckId(), pick.courseId);
            to.getCourse(pick.courseId).addItem(pick.item);
            pick.item.setMovedFrom(tag);
        }
        saveAllCourses(from);
        saveAllCourses(to);
        for (Pick pick : picks) {
            repository.insertTransfer(pick.item.getOrderItemId(), from.getCheckId(), to.getCheckId(),
                    pick.courseId, pick.courseId, from.getServerId(), at);
        }
    }

    /** Opens a new check on a table with the source check's server, in the current shift. */
    private Check openNewCheck(DiningTable table, Check like, int guestCount, LocalDateTime at) {
        Check check = new Check(0, table.getTableId(), like.getServerId(), like.getServerName(),
                repository.currentShiftId(), guestCount, CheckStatus.OPEN, at, null);
        for (Course course : courses) {
            check.addCourse(new Course(course.getCourseId(), course.getCourseNumber(), course.getCourseName()));
        }
        check.assignId(repository.insertCheck(check));
        table.addCheck(check);
        return check;
    }

    private static String[] previousTags(Pick[] picks) {
        String[] tags = new String[picks.length];
        for (int i = 0; i < picks.length; i++) {
            tags[i] = picks[i].item.getMovedFrom();
        }
        return tags;
    }

    private static ItemMove[] itemMoves(Pick[] picks, int fromCheckId, int toCheckId, String[] previousTags) {
        ItemMove[] moves = new ItemMove[picks.length];
        for (int i = 0; i < picks.length; i++) {
            moves[i] = ItemMove.moved(picks[i].item.getOrderItemId(), fromCheckId, picks[i].courseId,
                    picks[i].position, toCheckId, picks[i].courseId, previousTags[i]);
        }
        return moves;
    }

    private void saveAllCourses(Check check) {
        for (Course course : check.getCourses()) {
            repository.saveCourse(check, course);
        }
    }

    private Check findCheckWithItem(int orderItemId) {
        for (DiningTable table : tables) {
            for (Check check : table.getOpenChecks()) {
                if (check.findItem(orderItemId) != null) {
                    return check;
                }
            }
        }
        return null;
    }

    private Check findClosedCheck(int checkId) {
        for (Check check : closedChecks) {
            if (check.getCheckId() == checkId) {
                return check;
            }
        }
        return null;
    }

    private void removeClosed(Check check) {
        int position = closedChecks.indexOf(check);
        if (position != -1) {
            closedChecks.remove(position);
        }
    }

    /** Puts a reopened check back on its table in ID order, which is the order checks were opened. */
    private void restoreToTable(Check check) {
        DiningTable table = findTable(check.getTableId());
        int position = 0;
        for (Check open : table.getOpenChecks()) {
            if (open.getCheckId() > check.getCheckId()) {
                break;
            }
            position++;
        }
        table.restoreCheck(position, check);
    }

    private static int countInCourse(ItemMove[] moves, int checkId, int courseId) {
        int count = 0;
        for (ItemMove move : moves) {
            if (move.toCheckId() == checkId && move.toCourseId() == courseId) {
                count++;
            }
        }
        return count;
    }

    private CheckResponse toResponse(Check check) {
        DiningTable table = findTable(check.getTableId());
        return ResponseMapper.toCheck(check, table.getCheckLabel(check.getCheckId()), table.getTableNumber());
    }

    private ChangeResult changeResult(Check[] checks, int[] removedCheckIds, String message) {
        CheckResponse[] responses = new CheckResponse[checks.length];
        for (int i = 0; i < checks.length; i++) {
            responses[i] = toResponse(checks[i]);
        }
        return new ChangeResult(responses, removedCheckIds, ResponseMapper.undoState(undoManager), message);
    }

    /**
     * The time to record. The demo data is dated Dec 4, so a change made before
     * then would close a check before it opened; using the later of now and
     * the checks' opening times keeps every record in order.
     */
    private LocalDateTime now(Check... checks) {
        LocalDateTime at = LocalDateTime.now(clock).withNano(0);
        for (Check check : checks) {
            if (check.getOpenedAt().isAfter(at)) {
                at = check.getOpenedAt();
            }
        }
        return at;
    }

    private static String items(int count) {
        return count + (count == 1 ? " item" : " items");
    }

    private static String dollars(int cents) {
        return "$" + (cents / 100) + "." + (cents % 100 < 10 ? "0" : "") + (cents % 100);
    }
}
