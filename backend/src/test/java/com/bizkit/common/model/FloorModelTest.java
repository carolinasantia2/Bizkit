package com.bizkit.common.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Tests for Check, Course, DiningTable, OrderItem and AddOnChoice, using the
 * demo data from checks_orders_data.sql (Table 2's check 3 and Table 5).
 */
class FloorModelTest {

    private static final LocalDateTime OPENED = LocalDateTime.of(2026, 12, 4, 11, 5);
    private static final LocalDateTime LATER = OPENED.plusMinutes(30);

    private static final int APPS = 1;
    private static final int MAINS = 2;
    private static final int DESSERT = 3;

    /** A check with all three courses, as the repository will build it. */
    private static Check newCheck(int checkId, int tableId) {
        Check check = new Check(checkId, tableId, 2, "Maya R.", 1, 3, CheckStatus.OPEN, OPENED, null);
        check.addCourse(new Course(APPS, 1, "Apps"));
        check.addCourse(new Course(MAINS, 2, "Mains"));
        check.addCourse(new Course(DESSERT, 3, "Dessert"));
        return check;
    }

    private static OrderItem item(int id, int checkId, int courseId, String name, int priceCents) {
        return new OrderItem(id, checkId, 100 + id, name, courseId, 1, priceCents, null,
                ItemStatus.HELD, null, OPENED);
    }

    private static Payment payment(int paymentId, int checkId, int amountCents) {
        return new Payment(paymentId, checkId, 1, 2, amountCents, 0, LATER);
    }

    /** Table 2's demo check: Caesar in Apps; chicken parm and carbonara in Mains. */
    private Check table2;
    private OrderItem caesar;
    private OrderItem parm;
    private OrderItem carbonara;

    @BeforeEach
    void setUp() {
        table2 = newCheck(3, 2);
        caesar = item(7, 3, APPS, "Caesar salad", 1200);
        parm = item(8, 3, MAINS, "Chicken parm", 1950);
        carbonara = item(9, 3, MAINS, "Carbonara", 1850);
        caesar.markSent();
        table2.getCourse(APPS).addItem(caesar);
        table2.getCourse(MAINS).addItem(parm);
        table2.getCourse(MAINS).addItem(carbonara);
    }

    @Nested
    class Money {

        @Test
        void demoCheckTotalsFiftyDollars() {
            assertEquals(5000, table2.getTotalCents());
            assertEquals(0, table2.getPaidCents());
            assertEquals(5000, table2.getBalanceCents());
        }

        @Test
        void addOnsAreAddedToTheUnitPrice() {
            // Check 4's burger: 12.00 + Cheese 1.50 + Avocado 2.50 = 16.00
            ListInterface<AddOnChoice> addOns = new ArrayBasedList<>();
            addOns.add(new AddOnChoice(41, "Cheese", 150));
            addOns.add(new AddOnChoice(43, "Avocado", 250));
            OrderItem burger = new OrderItem(10, 4, 40, "Classic Burger", MAINS, 1, 1200, addOns,
                    ItemStatus.SENT, "Medium rare", OPENED);
            assertEquals(1200, burger.getUnitPriceCents());
            assertEquals(1600, burger.getUnitPriceWithAddOnsCents());
            assertEquals(1600, burger.getLineTotalCents());
        }

        @Test
        void quantityMultipliesTheLineTotal() {
            // Check 1's sodas: 2 x 3.00
            OrderItem sodas = new OrderItem(2, 1, 50, "Soda", APPS, 2, 300, null, ItemStatus.SENT, null, OPENED);
            assertEquals(600, sodas.getLineTotalCents());
        }

        @Test
        void freeAddOnCostsNothing() {
            ListInterface<AddOnChoice> addOns = new ArrayBasedList<>();
            addOns.add(new AddOnChoice(62, "Extra hot", 0));
            OrderItem wings = new OrderItem(13, 5, 22, "Wings", APPS, 1, 900, addOns, ItemStatus.SENT, null, OPENED);
            assertEquals(900, wings.getLineTotalCents());
        }

        @Test
        void addOnListIsCopiedSoLaterChangesDontLeakIn() {
            ListInterface<AddOnChoice> addOns = new ArrayBasedList<>();
            OrderItem fries = new OrderItem(18, 6, 20, "Fries", APPS, 1, 500, addOns, ItemStatus.SENT, null, OPENED);
            addOns.add(new AddOnChoice(60, "Truffle oil", 200));
            assertEquals(500, fries.getLineTotalCents());
        }
    }

    @Nested
    class Payments {

        @Test
        void partPaymentLowersTheBalanceButKeepsTheCheckOpen() {
            table2.addPayment(payment(1, 3, 2000));
            assertTrue(table2.hasPayment());
            assertEquals(2000, table2.getPaidCents());
            assertEquals(3000, table2.getBalanceCents());
            assertTrue(table2.isOpen(), "paying part of the bill doesn't close the check");
        }

        @Test
        void splitTenderCanCoverTheWholeBill() {
            table2.addPayment(payment(1, 3, 2000));
            table2.addPayment(payment(2, 3, 3000));
            assertEquals(0, table2.getBalanceCents());
            table2.markPaid(LATER);
            assertEquals(CheckStatus.PAID, table2.getStatus());
            assertEquals(LATER, table2.getClosedAt());
        }

        @Test
        void tipsDontCountTowardThePaidAmount() {
            table2.addPayment(new Payment(1, 3, 1, 2, 5000, 900, LATER));
            assertEquals(5000, table2.getPaidCents());
            assertEquals(0, table2.getBalanceCents());
        }

        @Test
        void cantPayMoreThanTheBalance() {
            assertThrows(IllegalArgumentException.class, () -> table2.addPayment(payment(1, 3, 5001)));
            assertFalse(table2.hasPayment());
        }

        @Test
        void cantPayAnotherChecksPayment() {
            assertThrows(IllegalArgumentException.class, () -> table2.addPayment(payment(1, 99, 1000)));
        }

        @Test
        void cantPayAPaidCheck() {
            table2.addPayment(payment(1, 3, 5000));
            table2.markPaid(LATER);
            assertThrows(IllegalStateException.class, () -> table2.addPayment(payment(2, 3, 1)));
        }
    }

    @Nested
    class CoursesAndItems {

        @Test
        void everyCheckHasAllCoursesInOrder() {
            assertEquals(3, table2.getCourses().size());
            assertEquals("Apps", table2.getCourses().get(0).getCourseName());
            assertEquals("Dessert", table2.getCourses().get(2).getCourseName());
            assertTrue(table2.getCourse(DESSERT).isEmpty());
        }

        @Test
        void coursesMustBeAddedInOrder() {
            Check check = new Check(20, 1, 1, "Jordan L.", 1, 2, CheckStatus.OPEN, OPENED, null);
            check.addCourse(new Course(MAINS, 2, "Mains"));
            assertThrows(IllegalArgumentException.class, () -> check.addCourse(new Course(APPS, 1, "Apps")));
        }

        @Test
        void positionComesFromTheList() {
            Course mains = table2.getCourse(MAINS);
            assertEquals(0, mains.positionOf(8));
            assertEquals(1, mains.positionOf(9));
            assertEquals(-1, mains.positionOf(7));
        }

        @Test
        void findItemSearchesEveryCourse() {
            assertSame(carbonara, table2.findItem(9));
            assertSame(caesar, table2.findItem(7));
            assertNull(table2.findItem(999));
            assertEquals(3, table2.getItemCount());
        }

        @Test
        void itemMustBeMovedBeforeItCanJoinAnotherCourse() {
            Course apps = table2.getCourse(APPS);
            assertThrows(IllegalArgumentException.class, () -> apps.addItem(parm));
        }

        @Test
        void multiSelectCourseMoveAndUndo() {
            // The demo: move parm and carbonara from Mains to Apps in one action.
            Course mains = table2.getCourse(MAINS);
            Course apps = table2.getCourse(APPS);

            // Remove from the highest position down, keeping their order.
            int[] positions = { mains.positionOf(8), mains.positionOf(9) };
            OrderItem[] moved = new OrderItem[positions.length];
            for (int i = positions.length - 1; i >= 0; i--) {
                moved[i] = mains.removeItem(positions[i]);
            }
            for (OrderItem item : moved) {
                item.moveTo(table2.getCheckId(), APPS);
                apps.addItem(item);
            }
            assertEquals("Apps [Caesar salad (item 7), Chicken parm (item 8), Carbonara (item 9)]", apps.toString());
            assertTrue(mains.isEmpty());
            assertEquals(5000, table2.getTotalCents(), "a course move doesn't change the total");

            // Undo: take them off Apps (highest first), restore to Mains ascending.
            for (int i = moved.length - 1; i >= 0; i--) {
                apps.removeItem(apps.positionOf(moved[i].getOrderItemId()));
            }
            for (int i = 0; i < moved.length; i++) {
                moved[i].moveTo(table2.getCheckId(), MAINS);
                mains.addItem(positions[i], moved[i]);
            }
            assertEquals("Mains [Chicken parm (item 8), Carbonara (item 9)]", mains.toString());
            assertEquals(1, apps.getItems().size());
        }

        @Test
        void movedFromTagCanBeSetAndRestored() {
            parm.setMovedFrom("Merged from Table 2");
            String previous = parm.getMovedFrom();
            parm.setMovedFrom("Moved from Table 4");
            parm.setMovedFrom(previous);
            assertEquals("Merged from Table 2", parm.getMovedFrom());
            parm.setMovedFrom(null);
            assertNull(parm.getMovedFrom());
        }

        @Test
        void sendingAnItemChangesItsStatus() {
            assertFalse(parm.isSent());
            parm.markSent();
            assertEquals(ItemStatus.SENT, parm.getStatus());
        }
    }

    @Nested
    class Status {

        @Test
        void closingAndReopeningForUndo() {
            Check emptied = newCheck(4, 4);
            emptied.close(LATER);
            assertEquals(CheckStatus.CLOSED, emptied.getStatus());
            emptied.reopen();
            assertTrue(emptied.isOpen());
            assertNull(emptied.getClosedAt());
        }

        @Test
        void aPaidCheckCantBeReopened() {
            table2.addPayment(payment(1, 3, 5000));
            table2.markPaid(LATER);
            assertThrows(IllegalStateException.class, table2::reopen);
        }

        @Test
        void cantCloseBeforeOpening() {
            assertThrows(IllegalArgumentException.class, () -> table2.close(OPENED.minusMinutes(1)));
        }

        @Test
        void openCheckCantHaveAClosingTime() {
            assertThrows(IllegalArgumentException.class,
                    () -> new Check(1, 1, 1, "Jordan L.", 1, 2, CheckStatus.OPEN, OPENED, LATER));
            assertThrows(IllegalArgumentException.class,
                    () -> new Check(1, 1, 1, "Jordan L.", 1, 2, CheckStatus.PAID, OPENED, null));
        }

        @Test
        void databaseCodesRoundTrip() {
            for (CheckStatus status : CheckStatus.values()) {
                assertEquals(status, CheckStatus.fromDbCode(status.getDbCode()));
            }
            assertEquals(ItemStatus.HELD, ItemStatus.fromDbCode('H'));
            assertThrows(IllegalArgumentException.class, () -> CheckStatus.fromDbCode('X'));
        }
    }

    @Nested
    class Tables {

        private DiningTable table5;
        private Check check5;
        private Check check6;

        @BeforeEach
        void setUpTable5() {
            table5 = new DiningTable(5, 5, "Patio", 4);
            check5 = newCheck(5, 5);
            check6 = newCheck(6, 5);
            check5.getCourse(APPS).addItem(item(13, 5, APPS, "Wings", 3000));
            check6.getCourse(MAINS).addItem(item(16, 6, MAINS, "Carbonara", 4350));
            table5.addCheck(check5);
            table5.addCheck(check6);
        }

        @Test
        void labelsComeFromPosition() {
            assertEquals("Check 1", table5.getCheckLabel(5));
            assertEquals("Check 2", table5.getCheckLabel(6));
            assertNull(table5.getCheckLabel(3));
        }

        @Test
        void openCountAndTotal() {
            assertEquals(2, table5.getOpenCheckCount());
            assertEquals(7350, table5.getOpenTotalCents());
        }

        @Test
        void removingACheckRelabelsTheRest() {
            assertSame(check5, table5.removeCheck(5));
            assertEquals("Check 1", table5.getCheckLabel(6));
            assertNull(table5.removeCheck(5));
        }

        @Test
        void restoringPutsTheCheckBackWithItsOldLabel() {
            table5.removeCheck(5);
            table5.restoreCheck(0, check5);
            assertEquals("Check 1", table5.getCheckLabel(5));
            assertEquals("Check 2", table5.getCheckLabel(6));
        }

        @Test
        void onlyOpenChecksForThisTableCanBeAdded() {
            assertThrows(IllegalArgumentException.class, () -> table5.addCheck(table2));
            Check closed = newCheck(30, 5);
            closed.close(LATER);
            assertThrows(IllegalArgumentException.class, () -> table5.addCheck(closed));
        }

        @Test
        void emptyTableHasNoChecks() {
            DiningTable table6 = new DiningTable(6, 6, "Patio", 4);
            assertEquals(0, table6.getOpenCheckCount());
            assertEquals(0, table6.getOpenTotalCents());
        }
    }

    @Nested
    class IdsAndEquality {

        @Test
        void savedItemsAreEqualById() {
            OrderItem copy = item(8, 3, MAINS, "Chicken parm", 1950);
            assertEquals(parm, copy);
            assertEquals(parm.hashCode(), copy.hashCode());
            assertEquals(1, table2.getCourse(MAINS).getItems().indexOf(item(9, 3, MAINS, "Carbonara", 1850)));
        }

        @Test
        void unsavedItemsOnlyEqualThemselves() {
            OrderItem first = item(0, 3, APPS, "Fries", 500);
            OrderItem second = item(0, 3, APPS, "Fries", 500);
            assertNotEquals(first, second);
            assertEquals(first, first);
        }

        @Test
        void idIsAssignedOnceAfterSaving() {
            OrderItem fresh = item(0, 3, APPS, "Fries", 500);
            fresh.assignId(22);
            assertEquals(22, fresh.getOrderItemId());
            assertThrows(IllegalStateException.class, () -> fresh.assignId(23));

            Check newCheck = newCheck(0, 6);
            newCheck.assignId(8);
            assertEquals(8, newCheck.getCheckId());
            assertThrows(IllegalStateException.class, () -> newCheck.assignId(9));
        }

        @Test
        void savedChecksAreEqualById() {
            assertEquals(table2, newCheck(3, 2));
            assertNotEquals(newCheck(0, 2), newCheck(0, 2));
        }

        @Test
        void invalidValuesAreRejected() {
            assertThrows(IllegalArgumentException.class, () -> item(-1, 3, APPS, "Fries", 500));
            assertThrows(IllegalArgumentException.class,
                    () -> new OrderItem(1, 3, 20, "Fries", APPS, 0, 500, null, ItemStatus.HELD, null, OPENED));
            assertThrows(IllegalArgumentException.class, () -> new AddOnChoice(41, "Cheese", -1));
            assertThrows(IllegalArgumentException.class,
                    () -> new Check(1, 1, 1, "Jordan L.", 1, 0, CheckStatus.OPEN, OPENED, null));
            assertThrows(IllegalArgumentException.class, () -> new DiningTable(1, 1, "Main dining", 0));
        }
    }
}
