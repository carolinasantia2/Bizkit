package com.bizkit.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bizkit.common.api.ApiShapes.ChangeResult;
import com.bizkit.common.api.ApiShapes.CheckResponse;
import com.bizkit.common.api.ApiShapes.UndoState;
import com.bizkit.common.error.ApiException;
import com.bizkit.common.error.ErrorCodes;
import com.bizkit.common.model.Course;
import com.bizkit.common.model.ItemStatus;
import com.bizkit.floor.FakeFloorRepository;
import com.bizkit.floor.FloorDtos;
import com.bizkit.floor.FloorService;
import com.bizkit.menu.FakeMenuRepository;
import com.bizkit.menu.MenuService;
import com.bizkit.order.OrderDtos.AddItemRequest;
import com.bizkit.order.OrderDtos.OpenCheckRequest;
import com.bizkit.order.OrderDtos.SendRequest;
import com.bizkit.undo.FloorUndoTarget;
import com.bizkit.undo.OrderUndoTarget;
import com.bizkit.undo.UndoManager;
import com.bizkit.undo.UndoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * OrderService on the demo floor (FakeFloorRepository, same data as the seed)
 * and the demo menu (FakeMenuRepository). Check 3 is on Table 2: a Caesar salad
 * (sent) in Apps, a chicken parm and a carbonara (held) in Mains, $50.00.
 * Check 1 is paid. Table 1 has no checks.
 */
class OrderServiceTest {

    private FakeFloorRepository floorRepository;
    private FakeOrderRepository orders;
    private UndoManager undo;
    private FloorService floor;
    private OrderService service;
    private UndoService undoService;

    @BeforeEach
    void setUp() {
        floorRepository = new FakeFloorRepository();
        orders = new FakeOrderRepository();
        undo = new UndoManager();
        floor = new FloorService(floorRepository, undo);
        service = new OrderService(floor, floorRepository, orders, new MenuService(new FakeMenuRepository()), undo);
        undoService = new UndoService(undo, new FloorUndoTarget(floor), new OrderUndoTarget(service));
    }

    // ---------- helpers ----------

    private static void error(int status, String code, Runnable call) {
        ApiException e = assertThrows(ApiException.class, call::run);
        assertEquals(status, e.getStatus().value());
        assertEquals(code, e.getCode());
    }

    private static AddItemRequest item(int menuItemId, int... addOnIds) {
        return new AddItemRequest(menuItemId, addOnIds, null, null, null);
    }

    private Course course(int checkId, int courseId) {
        return floor.findOpenCheck(checkId).getCourse(courseId);
    }

    private void partPay(int checkId) {
        floor.pay(checkId, new FloorDtos.PaymentRequest("CASH", 1000, 0, null, null, 2000));
    }

    // ======================================================================
    @Nested
    class AddItem {

        @Test
        void burgerWithCheeseAndBacon_goesToTheEndOfMains() {
            ChangeResult result = service.addItem(3, item(40, 41, 42));

            CheckResponse check = result.checks()[0];
            assertEquals(6550, check.totalCents());                         // 5000 + 1550
            assertEquals(3, check.courses()[1].items().length);
            assertEquals("Classic Burger", check.courses()[1].items()[2].name());
            assertEquals(1550, check.courses()[1].items()[2].unitPriceCents());
            assertEquals("HELD", check.courses()[1].items()[2].status());
            assertEquals("Added Classic Burger to Table 2", result.message());
            assertEquals("Added Classic Burger", result.undo().label());
        }

        @Test
        void savesTheBasePriceAndEachAddOnSeparately() {
            service.addItem(3, item(40, 41, 42));
            int[] saved = orders.inserted.get(0);
            assertEquals(1200, saved[1]);           // decision 7: base price only
            assertEquals(2, saved[2]);              // position: end of Mains
            assertEquals(2, orders.addOnRowsInserted);
        }

        @Test
        void drinkWithNoDefaultCourse_goesToCourse1() {
            service.addItem(3, item(50));
            assertEquals(2, course(3, 1).getItems().size());
            assertEquals("Soda", course(3, 1).getItems().get(1).getName());
        }

        @Test
        void requestedCourseWinsOverTheDefault() {
            service.addItem(3, new AddItemRequest(30, null, 1, null, null));
            assertEquals("Chicken parm", course(3, 1).getItems().get(1).getName());
        }

        @Test
        void quantityAndSpecialRequestAreKept() {
            ChangeResult result = service.addItem(3, new AddItemRequest(50, null, null, 2, " No ice "));
            assertEquals(5600, result.checks()[0].totalCents());            // 5000 + 2 x 300
            assertEquals("No ice", course(3, 1).getItems().get(1).getSpecialRequest());
        }

        @Test
        void addingToAPartPaidCheckIsAllowed() {
            partPay(3);
            ChangeResult result = service.addItem(3, item(70));
            assertEquals(5700, result.checks()[0].totalCents());
            assertEquals(4700, result.checks()[0].balanceCents());          // 5700 - 1000 paid
        }

        @Test
        void soldOutItemIs409() {
            error(409, ErrorCodes.ITEM_UNAVAILABLE, () -> service.addItem(3, item(72)));
        }

        @Test
        void badInputIs400() {
            error(400, ErrorCodes.VALIDATION_FAILED, () -> service.addItem(3, null));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> service.addItem(3, new AddItemRequest(null, null, null, null, null)));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> service.addItem(3, new AddItemRequest(40, null, null, 0, null)));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> service.addItem(3, item(11)));      // a category
            error(400, ErrorCodes.VALIDATION_FAILED, () -> service.addItem(3, item(40, 45)));  // Veggie Burger's cheese
            error(400, ErrorCodes.VALIDATION_FAILED, () -> service.addItem(3, new AddItemRequest(40, null, 9, null, null)));
        }

        @Test
        void missingMenuEntryOrCheckIs404() {
            error(404, ErrorCodes.MENU_ENTRY_NOT_FOUND, () -> service.addItem(3, item(999)));
            error(404, ErrorCodes.CHECK_NOT_FOUND, () -> service.addItem(99, item(40)));
        }

        @Test
        void paidCheckIs409() {
            error(409, ErrorCodes.CHECK_ALREADY_PAID, () -> service.addItem(1, item(40)));
        }
    }

    // ======================================================================
    @Nested
    class RemoveItem {

        @Test
        void heldItemIsRemoved() {
            ChangeResult result = service.removeItem(3, 9);       // the carbonara
            assertEquals(1, result.checks()[0].courses()[1].items().length);
            assertEquals(3150, result.checks()[0].totalCents());
            assertEquals(9, (int) orders.deleted.get(0));
            assertEquals("Removed Carbonara from Table 2", result.message());
            assertEquals("Removed Carbonara", result.undo().label());
        }

        @Test
        void sentItemIs409() {
            error(409, ErrorCodes.ITEM_ALREADY_SENT, () -> service.removeItem(3, 7));
        }

        @Test
        void partPaidCheckIs409() {
            partPay(3);
            error(409, ErrorCodes.CHECK_HAS_PAYMENT, () -> service.removeItem(3, 9));
        }

        @Test
        void itemNotOnTheCheckIs404() {
            error(404, ErrorCodes.ITEM_NOT_FOUND, () -> service.removeItem(3, 20));
            error(404, ErrorCodes.CHECK_NOT_FOUND, () -> service.removeItem(99, 9));
        }
    }

    // ======================================================================
    @Nested
    class Send {

        @Test
        void sendsTheHeldItemsInTheChosenCourses() {
            ChangeResult result = service.send(3, new SendRequest(new int[] { 2 }));
            assertEquals(ItemStatus.SENT, course(3, 2).getItems().get(0).getStatus());
            assertEquals(ItemStatus.SENT, course(3, 2).getItems().get(1).getStatus());
            assertEquals(2, orders.sent.size());
            assertEquals("Sent 2 items to the kitchen", result.message());
        }

        @Test
        void withNoCoursesSendsEverythingHeld() {
            service.send(7, null);                                 // soda and avocado toast
            assertEquals(2, orders.sent.size());
        }

        @Test
        void isNotUndoable() {
            service.removeItem(3, 9);
            ChangeResult result = service.send(3, null);
            assertEquals("Removed Carbonara", result.undo().label()); // the stack is unchanged
        }

        @Test
        void nothingHeldOrUnknownCourseIs400() {
            error(400, ErrorCodes.VALIDATION_FAILED, () -> service.send(4, null));       // all sent
            error(400, ErrorCodes.VALIDATION_FAILED, () -> service.send(3, new SendRequest(new int[] { 9 })));
        }

        @Test
        void sendingOnAPartPaidCheckIsAllowed() {
            partPay(3);
            service.send(3, null);
            assertEquals(2, orders.sent.size());
        }
    }

    // ======================================================================
    @Nested
    class OpenCheck {

        @Test
        void opensAnEmptyCheckWithEveryCourse() {
            ChangeResult result = service.openCheck(new OpenCheckRequest(1, 2, 2));
            CheckResponse check = result.checks()[0];
            assertEquals(8, check.checkId());
            assertEquals("Check 1", check.checkLabel());
            assertEquals("Maya R.", check.serverName());
            assertEquals("OPEN", check.status());
            assertEquals(3, check.courses().length);
            assertEquals(0, check.totalCents());
            assertEquals("Opened Check 1 on Table 1", result.message());
            assertEquals(1, floor.findTable(1).getOpenCheckCount());
        }

        @Test
        void secondCheckOnATableIsCheck2() {
            ChangeResult result = service.openCheck(new OpenCheckRequest(2, 2, 1));
            assertEquals("Check 2", result.checks()[0].checkLabel());
        }

        @Test
        void badInputIs400() {
            error(400, ErrorCodes.VALIDATION_FAILED, () -> service.openCheck(null));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> service.openCheck(new OpenCheckRequest(1, 2, 0)));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> service.openCheck(new OpenCheckRequest(null, 2, 2)));
            error(400, ErrorCodes.VALIDATION_FAILED, () -> service.openCheck(new OpenCheckRequest(1, 4, 2))); // the host
        }

        @Test
        void unknownTableOrEmployeeIs404() {
            error(404, ErrorCodes.TABLE_NOT_FOUND, () -> service.openCheck(new OpenCheckRequest(99, 2, 2)));
            error(404, ErrorCodes.EMPLOYEE_NOT_FOUND, () -> service.openCheck(new OpenCheckRequest(1, 99, 2)));
        }
    }

    // ======================================================================
    @Nested
    class UndoForOrders {

        @Test
        void undoingAnAddRemovesTheItem() {
            service.addItem(3, item(40, 41, 42));
            int newId = orders.inserted.get(0)[0];

            ChangeResult result = undoService.undo();

            assertEquals(2, course(3, 2).getItems().size());
            assertEquals(newId, (int) orders.deleted.get(0));
            assertEquals(5000, result.checks()[0].totalCents());
            assertEquals("Undid: Added Classic Burger", result.message());
            assertFalse(result.undo().canUndo());
        }

        @Test
        void undoingARemovalPutsTheItemBackInItsPlace() {
            service.removeItem(3, 8);                              // the parm, position 0
            undoService.undo();

            assertEquals("Chicken parm", course(3, 2).getItems().get(0).getName());
            assertEquals("Carbonara", course(3, 2).getItems().get(1).getName());
            assertEquals(8, orders.reinserted.get(0)[0]);
            assertEquals(0, orders.reinserted.get(0)[1]);
        }

        @Test
        void undoingAnOpenCheckClosesIt() {
            service.openCheck(new OpenCheckRequest(1, 2, 2));
            ChangeResult result = undoService.undo();

            assertEquals(0, floor.findTable(1).getOpenCheckCount());
            assertNull(floor.findOpenCheck(8));
            assertEquals(1, result.removedCheckIds().length);
            assertEquals(8, result.removedCheckIds()[0]);
        }

        @Test
        void anAddedItemThatWasSentIsBlocked() {
            service.addItem(3, item(50));
            service.send(3, null);

            UndoState state = undoService.state();
            assertTrue(state.blocked());
            assertEquals("Added Soda", state.label());
            error(409, ErrorCodes.UNDO_NOT_POSSIBLE, () -> undoService.undo());
        }

        @Test
        void anOpenedCheckWithItemsIsBlocked() {
            service.openCheck(new OpenCheckRequest(1, 2, 2));
            service.addItem(8, item(50));
            undo.pop();                                            // drop "Added Soda" to reach "Opened Check 1"

            assertTrue(undoService.state().blocked());
        }

        @Test
        void aPartPaidCheckBlocksOrderUndo() {
            service.addItem(3, item(70));
            partPay(3);

            UndoState state = undoService.state();
            assertTrue(state.blocked());
            assertEquals("Can't undo: Table 2 has a payment", state.blockedReason());
        }

        @Test
        void undoIsAvailableRightAfterAnOrderAction() {
            service.addItem(3, item(70));
            UndoState state = undoService.state();
            assertTrue(state.canUndo());
            assertFalse(state.blocked());
        }
    }
}
