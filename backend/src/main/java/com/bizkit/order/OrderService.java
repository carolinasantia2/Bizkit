package com.bizkit.order;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.adt.tree.EntryType;
import com.bizkit.adt.tree.MenuNode;
import com.bizkit.adt.tree.MenuTreeInterface;
import com.bizkit.common.api.ApiShapes.ChangeResult;
import com.bizkit.common.api.ApiShapes.CheckResponse;
import com.bizkit.common.api.ResponseMapper;
import com.bizkit.common.error.ApiException;
import com.bizkit.common.error.ErrorCodes;
import com.bizkit.common.model.AddOnChoice;
import com.bizkit.common.model.Check;
import com.bizkit.common.model.Course;
import com.bizkit.common.model.DiningTable;
import com.bizkit.common.model.ItemStatus;
import com.bizkit.common.model.OrderItem;
import com.bizkit.floor.FloorRepository;
import com.bizkit.floor.FloorService;
import com.bizkit.menu.MenuService;
import com.bizkit.order.OrderDtos.AddItemRequest;
import com.bizkit.order.OrderDtos.OpenCheckRequest;
import com.bizkit.order.OrderDtos.SendRequest;
import com.bizkit.order.OrderRepository.EmployeeInfo;
import com.bizkit.undo.ItemMove;
import com.bizkit.undo.UndoAction;
import com.bizkit.undo.UndoManagerInterface;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Scenario 1, "Take an order": opening a check, adding an item with add-ons,
 * removing a held item and sending items to the kitchen, plus the order side
 * of Undo (OPEN_CHECK, ADD_ITEM, REMOVE_ITEM).
 *
 * <p>Checks live in the floor service's in-memory floor, shared with the
 * Tables screen. Every change runs through {@code FloorService.changeFloor},
 * so it uses the floor's lock and transaction: if saving fails, the floor is
 * reloaded from the database. Prices come from the MenuTree.
 *
 * <p>Each endpoint checks, in the same order as the floor endpoints: bad input
 * (400), then anything not found (404), then the check's or item's state
 * (409), then whether the change makes sense (400).
 */
@Service
public class OrderService {

    private final FloorService floor;
    private final FloorRepository floorRepository;
    private final OrderRepository orders;
    private final MenuService menu;
    private final UndoManagerInterface undoManager;
    private final Clock clock;

    @Autowired
    public OrderService(FloorService floor, FloorRepository floorRepository, OrderRepository orders,
                        MenuService menu, UndoManagerInterface undoManager) {
        this(floor, floorRepository, orders, menu, undoManager, Clock.systemDefaultZone());
    }

    /** For tests, which may fix the clock. */
    OrderService(FloorService floor, FloorRepository floorRepository, OrderRepository orders,
                 MenuService menu, UndoManagerInterface undoManager, Clock clock) {
        this.floor = floor;
        this.floorRepository = floorRepository;
        this.orders = orders;
        this.menu = menu;
        this.undoManager = undoManager;
        this.clock = clock;
    }

    // ======================================================================
    // POST /checks
    // ======================================================================

    public ChangeResult openCheck(OpenCheckRequest request) {
        if (request == null) {
            throw ApiException.validationFailed("The request body is required.");
        }
        if (request.tableId() == null || request.serverId() == null) {
            throw ApiException.validationFailed("tableId and serverId are required.");
        }
        int guests = request.guestCount() == null ? 0 : request.guestCount();
        if (guests < 1) {
            throw ApiException.validationFailed("guestCount must be at least 1.");
        }
        int tableId = request.tableId();
        int serverId = request.serverId();
        DiningTable table = floor.findTable(tableId);
        if (table == null) {
            throw ApiException.notFound(ErrorCodes.TABLE_NOT_FOUND, "Table " + tableId + " does not exist.");
        }
        EmployeeInfo server = orders.findEmployee(serverId);
        if (server == null) {
            throw ApiException.notFound(ErrorCodes.EMPLOYEE_NOT_FOUND, "Employee " + serverId + " does not exist.");
        }
        if (!server.isServer()) {
            throw ApiException.validationFailed(server.displayName() + " isn't a server.");
        }

        Check created = floor.changeFloor(() -> floor.openCheck(tableId, serverId, server.displayName(), guests));

        String label = "Opened " + table.getCheckLabel(created.getCheckId());
        undoManager.push(UndoAction.openCheck(label, created.getCheckId()));
        return result(new Check[] { created }, new int[0], label + " on Table " + table.getTableNumber());
    }

    // ======================================================================
    // POST /checks/{checkId}/items
    // ======================================================================

    public ChangeResult addItem(int checkId, AddItemRequest request) {
        if (request == null) {
            throw ApiException.validationFailed("The request body is required.");
        }
        if (request.menuItemId() == null) {
            throw ApiException.validationFailed("menuItemId is required.");
        }
        int quantity = request.quantity() == null ? 1 : request.quantity();
        if (quantity < 1) {
            throw ApiException.validationFailed("quantity must be at least 1.");
        }
        int[] addOnIds = request.addOnIds() == null ? new int[0] : request.addOnIds();
        String specialRequest = request.specialRequest() == null || request.specialRequest().isBlank()
                ? null : request.specialRequest().trim();
        if (specialRequest != null && specialRequest.length() > 120) {
            throw ApiException.validationFailed("specialRequest is limited to 120 characters.");
        }

        MenuTreeInterface tree = menu.tree();
        MenuNode menuItem = MenuService.requireEntry(tree, request.menuItemId());
        ListInterface<MenuNode> addOnNodes = MenuService.distinctEntries(tree, addOnIds);
        Check check = floor.requireOpenCheck(checkId, false); // adding is allowed on a part-paid check
        if (menuItem.getType() != EntryType.ITEM) {
            throw ApiException.validationFailed(menuItem.getName() + " is a " + menuItem.getType() + ", not an item.");
        }
        if (!menuItem.isAvailable()) {
            throw ApiException.conflict(ErrorCodes.ITEM_UNAVAILABLE, menuItem.getName() + " is sold out.");
        }
        try {
            tree.priceWithAddOns(menuItem.getEntryId(), addOnIds); // checks each add-on belongs to this item
        } catch (IllegalArgumentException e) {
            throw ApiException.validationFailed(e.getMessage());
        }
        Course course = chooseCourse(check, request.courseId(), menuItem);

        // Decision 7: the item keeps its own price, each add-on keeps its own price.
        ListInterface<AddOnChoice> addOns = new ArrayBasedList<>();
        for (MenuNode addOn : addOnNodes) {
            addOns.add(new AddOnChoice(addOn.getEntryId(), addOn.getName(), addOn.getPriceCents()));
        }
        OrderItem item = new OrderItem(0, checkId, menuItem.getEntryId(), menuItem.getName(), course.getCourseId(),
                quantity, menuItem.getPriceCents(), addOns, ItemStatus.HELD, specialRequest, now(check));

        int position = floor.changeFloor(() -> {
            int at = course.getItems().size(); // the end of the course
            item.assignId(orders.insertItem(item, at));
            orders.insertAddOns(item.getOrderItemId(), item.getAddOns());
            course.addItem(item);
            return at;
        });

        String label = "Added " + menuItem.getName();
        undoManager.push(UndoAction.addItem(label,
                ItemMove.inPlace(item.getOrderItemId(), checkId, course.getCourseId(), position)));
        return result(new Check[] { check }, new int[0], label + " to Table " + tableNumberOf(check));
    }

    /** The requested course; otherwise the item's default course; otherwise course 1 (drinks). */
    private static Course chooseCourse(Check check, Integer requestedCourseId, MenuNode menuItem) {
        if (requestedCourseId != null) {
            Course course = check.getCourse(requestedCourseId);
            if (course == null) {
                throw ApiException.validationFailed("Course " + requestedCourseId + " does not exist.");
            }
            return course;
        }
        if (menuItem.getDefaultCourseId() != MenuNode.NO_COURSE) {
            Course course = check.getCourse(menuItem.getDefaultCourseId());
            if (course != null) {
                return course;
            }
        }
        return check.getCourses().get(0);
    }

    // ======================================================================
    // DELETE /checks/{checkId}/items/{orderItemId}
    // ======================================================================

    public ChangeResult removeItem(int checkId, int orderItemId) {
        Check check = floor.requireOpenCheck(checkId, false);
        OrderItem item = check.findItem(orderItemId);
        if (item == null) {
            throw ApiException.notFound(ErrorCodes.ITEM_NOT_FOUND, "Item " + orderItemId + " isn't on check " + checkId + ".");
        }
        if (item.isSent()) {
            throw ApiException.conflict(ErrorCodes.ITEM_ALREADY_SENT, "Sent to kitchen. Removing it needs a void, "
                    + "which isn't part of this version.");
        }
        if (check.hasPayment()) {
            throw ApiException.conflict(ErrorCodes.CHECK_HAS_PAYMENT, "This check has a payment, so items can't be "
                    + "taken off it. That needs a manager refund, which isn't part of this version.");
        }
        Course course = check.getCourse(item.getCourseId());
        int position = course.positionOf(orderItemId); // recorded before anything changes

        floor.changeFloor(() -> {
            course.removeItem(position);
            orders.deleteItem(orderItemId);
            floorRepository.saveCourse(check, course); // the items after it moved up one
            return null;
        });

        String label = "Removed " + item.getName();
        undoManager.push(UndoAction.removeItem(label,
                ItemMove.inPlace(orderItemId, checkId, course.getCourseId(), position), item));
        return result(new Check[] { check }, new int[0], label + " from Table " + tableNumberOf(check));
    }

    // ======================================================================
    // POST /checks/{checkId}/send
    // ======================================================================

    public ChangeResult send(int checkId, SendRequest request) {
        int[] courseIds = request == null ? null : request.courseIds();
        Check check = floor.requireOpenCheck(checkId, false); // sending is allowed on a part-paid check
        if (courseIds != null) {
            for (int courseId : courseIds) {
                if (check.getCourse(courseId) == null) {
                    throw ApiException.validationFailed("Course " + courseId + " does not exist.");
                }
            }
        }
        ListInterface<OrderItem> toSend = new ArrayBasedList<>();
        for (Course course : check.getCourses()) {
            if (courseIds != null && !contains(courseIds, course.getCourseId())) {
                continue;
            }
            for (OrderItem item : course.getItems()) {
                if (!item.isSent()) {
                    toSend.add(item);
                }
            }
        }
        if (toSend.isEmpty()) {
            throw ApiException.validationFailed("There are no held items to send.");
        }

        floor.changeFloor(() -> {
            for (OrderItem item : toSend) {
                item.markSent();
                orders.updateItemStatus(item.getOrderItemId(), ItemStatus.SENT);
            }
            return null;
        });

        // Not undoable: the kitchen already has the ticket. The Undo stack is unchanged.
        int count = toSend.size();
        return result(new Check[] { check }, new int[0],
                "Sent " + count + (count == 1 ? " item" : " items") + " to the kitchen");
    }

    // ======================================================================
    // Undo: the order side (OPEN_CHECK, ADD_ITEM, REMOVE_ITEM)
    // ======================================================================

    /**
     * True if the entry can still be undone (decision 8 in docs/api.md):
     * an opened check is still open and empty; an added item is still where it
     * was added and still held (removing a sent item would be a void); a
     * removed item's check is still open and its old position still exists.
     */
    public boolean isWhereLeft(UndoAction action) {
        switch (action.getType()) {
            case OPEN_CHECK: {
                Check check = floor.findOpenCheck(action.getCreatedCheckId());
                return check != null && check.hasNoItems();
            }
            case ADD_ITEM: {
                ItemMove move = action.getMoves()[0];
                Course course = courseOf(move);
                int position = course == null ? -1 : course.positionOf(move.orderItemId());
                return position != -1 && !course.getItems().get(position).isSent();
            }
            case REMOVE_ITEM: {
                ItemMove move = action.getMoves()[0];
                Check check = floor.findOpenCheck(move.fromCheckId());
                Course course = courseOf(move);
                return course != null && move.fromPosition() <= course.getItems().size()
                        && check.findItem(move.orderItemId()) == null;
            }
            default:
                return false;
        }
    }

    /**
     * Reverses an OPEN_CHECK, ADD_ITEM or REMOVE_ITEM entry that the undo
     * endpoint has popped. The undo endpoint has already checked the payment
     * rule; it is checked again here so this method is safe on its own.
     */
    public ChangeResult revert(UndoAction action) {
        for (int checkId : action.getTouchedCheckIds()) {
            Check open = floor.findOpenCheck(checkId);
            if (open != null && open.hasPayment()) {
                throw ApiException.conflict(ErrorCodes.CHECK_HAS_PAYMENT, "Can't undo: check " + checkId + " has a payment.");
            }
        }
        if (!isWhereLeft(action)) {
            throw ApiException.conflict(ErrorCodes.UNDO_NOT_POSSIBLE, "Can't undo: an item has moved since.");
        }
        String message = "Undid: " + action.getLabel();
        switch (action.getType()) {
            case OPEN_CHECK: {
                int checkId = action.getCreatedCheckId();
                Check check = floor.findOpenCheck(checkId);
                DiningTable table = floor.findTable(check.getTableId());
                floor.changeFloor(() -> {
                    check.close(now(check));
                    floorRepository.updateCheckStatus(check);
                    table.removeCheck(checkId);
                    return null;
                });
                return result(new Check[0], new int[] { checkId }, message);
            }
            case ADD_ITEM: {
                ItemMove move = action.getMoves()[0];
                Check check = floor.findOpenCheck(move.fromCheckId());
                Course course = check.getCourse(move.fromCourseId());
                floor.changeFloor(() -> {
                    course.removeItem(course.positionOf(move.orderItemId()));
                    orders.deleteItem(move.orderItemId());
                    floorRepository.saveCourse(check, course);
                    return null;
                });
                return result(new Check[] { check }, new int[0], message);
            }
            case REMOVE_ITEM: {
                ItemMove move = action.getMoves()[0];
                OrderItem item = action.getRemovedItem();
                Check check = floor.findOpenCheck(move.fromCheckId());
                Course course = check.getCourse(move.fromCourseId());
                floor.changeFloor(() -> {
                    course.addItem(move.fromPosition(), item);
                    orders.reinsertItem(item, move.fromPosition());
                    orders.insertAddOns(item.getOrderItemId(), item.getAddOns());
                    floorRepository.saveCourse(check, course); // the items after it moved down one
                    return null;
                });
                return result(new Check[] { check }, new int[0], message);
            }
            default:
                throw new IllegalArgumentException(action.getType() + " is reverted by the floor service.");
        }
    }

    // ======================================================================
    // Helpers
    // ======================================================================

    /** The course an in-place move refers to, or null if its check isn't open or lacks the course. */
    private Course courseOf(ItemMove move) {
        Check check = floor.findOpenCheck(move.fromCheckId());
        return check == null ? null : check.getCourse(move.fromCourseId());
    }

    private int tableNumberOf(Check check) {
        return floor.findTable(check.getTableId()).getTableNumber();
    }

    private ChangeResult result(Check[] checks, int[] removedCheckIds, String message) {
        CheckResponse[] responses = new CheckResponse[checks.length];
        for (int i = 0; i < checks.length; i++) {
            DiningTable table = floor.findTable(checks[i].getTableId());
            responses[i] = ResponseMapper.toCheck(checks[i], table.getCheckLabel(checks[i].getCheckId()),
                    table.getTableNumber());
        }
        return new ChangeResult(responses, removedCheckIds, ResponseMapper.undoState(undoManager), message);
    }

    /**
     * The time to record. The demo data is dated Dec 4, so an item added before
     * then would be "added" before its check opened; using the later of now and
     * the check's opening time keeps every record in order, as the floor does.
     */
    private LocalDateTime now(Check check) {
        LocalDateTime at = LocalDateTime.now(clock).withNano(0);
        return check.getOpenedAt().isAfter(at) ? check.getOpenedAt() : at;
    }

    private static boolean contains(int[] values, int value) {
        for (int v : values) {
            if (v == value) {
                return true;
            }
        }
        return false;
    }
}
