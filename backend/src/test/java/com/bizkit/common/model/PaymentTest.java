package com.bizkit.common.model;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PaymentTest {

    private static final LocalDateTime PAID_AT = LocalDateTime.of(2026, 12, 4, 11, 30);

    // An unsaved gift card payment of $30.00 on check 3, shift 1, taken by employee 2.
    private static Payment unsaved() {
        return new Payment(0, 3, 1, 2, 3000, 0, PAID_AT);
    }

    @Test
    void paymentIdZeroMeansNotSavedYet() {
        assertEquals(0, unsaved().getPaymentId());
    }

    @Test
    void negativePaymentIdIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Payment(-1, 3, 1, 2, 3000, 0, PAID_AT));
    }

    @Test
    void savedPaymentKeepsItsId() {
        Payment p = new Payment(7, 3, 1, 2, 3000, 0, PAID_AT);
        assertEquals(7, p.getPaymentId());
        assertThrows(IllegalStateException.class, () -> p.assignId(8));
        assertEquals(7, p.getPaymentId());
    }

    @Test
    void assignIdSetsTheRealIdOnlyOnce() {
        Payment p = unsaved();
        p.assignId(42);
        assertEquals(42, p.getPaymentId());
        assertThrows(IllegalStateException.class, () -> p.assignId(43));
        assertEquals(42, p.getPaymentId());
    }

    @Test
    void assignIdRejectsZeroAndNegative() {
        Payment p = unsaved();
        assertThrows(IllegalArgumentException.class, () -> p.assignId(0));
        assertThrows(IllegalArgumentException.class, () -> p.assignId(-5));
        assertEquals(0, p.getPaymentId());
    }

    @Test
    void otherIdsMustStillBePositive() {
        assertThrows(IllegalArgumentException.class, () -> new Payment(0, 0, 1, 2, 3000, 0, PAID_AT));
        assertThrows(IllegalArgumentException.class, () -> new Payment(0, 3, 0, 2, 3000, 0, PAID_AT));
        assertThrows(IllegalArgumentException.class, () -> new Payment(0, 3, 1, 0, 3000, 0, PAID_AT));
        assertThrows(IllegalArgumentException.class, () -> new Payment(0, -3, 1, 2, 3000, 0, PAID_AT));
    }

    @Test
    void cardPaymentCanBeSavedLater() {
        CardPayment card = new CardPayment(0, 3, 1, 2, 2000, 300, PAID_AT, "4242", "AUTH123");
        assertEquals(0, card.getPaymentId());
        assertEquals(PaymentType.CARD, card.getPaymentType());
        card.assignId(11);
        assertEquals(11, card.getPaymentId());
        assertEquals("4242", card.getCardLastFour());
        assertEquals(2300, card.getTotalChargedCents());
    }

    @Test
    void cashChangeDueIsStillRight() {
        // $30.00 toward the check plus a $5.00 tip, paid with $40.00: $5.00 change.
        CashPayment cash = new CashPayment(0, 3, 1, 2, 3000, 500, PAID_AT, 4000);
        assertEquals(PaymentType.CASH, cash.getPaymentType());
        assertEquals(500, cash.getChangeDueCents());
        cash.assignId(12);
        assertEquals(12, cash.getPaymentId());
        assertEquals(500, cash.getChangeDueCents());
    }

    @Test
    void cashStillHasToCoverAmountPlusTip() {
        assertThrows(IllegalArgumentException.class, () -> new CashPayment(0, 3, 1, 2, 3000, 500, PAID_AT, 3400));
    }
}
