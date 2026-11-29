package com.bizkit.common.model;

import java.time.LocalDateTime;

/**
 * One payment toward a check (PAYMENT). A check can have several, such as card
 * plus cash. Money is in integer cents, like the API; repositories convert to
 * and from the DECIMAL(8,2) columns.
 *
 * <p>Card and cash payments use the subclasses; this class itself represents
 * "other" tenders such as gift cards, which have no extra fields.
 */
public class Payment {

    private final int paymentId;
    private final int checkId;
    private final int shiftId;
    private final int processedByEmployeeId;
    private final int amountCents;
    private final int tipCents;
    private final PaymentType paymentType;
    private final LocalDateTime paidAt;

    /** Creates an OTHER payment. */
    public Payment(int paymentId, int checkId, int shiftId, int processedByEmployeeId,
                   int amountCents, int tipCents, LocalDateTime paidAt) {
        this(paymentId, checkId, shiftId, processedByEmployeeId, amountCents, tipCents,
                PaymentType.OTHER, paidAt);
    }

    /** For the subclasses, which fix the type. */
    protected Payment(int paymentId, int checkId, int shiftId, int processedByEmployeeId,
                      int amountCents, int tipCents, PaymentType paymentType, LocalDateTime paidAt) {
        requirePositiveId(paymentId, "paymentId");
        requirePositiveId(checkId, "checkId");
        requirePositiveId(shiftId, "shiftId");
        requirePositiveId(processedByEmployeeId, "processedByEmployeeId");
        if (amountCents <= 0) {
            throw new IllegalArgumentException("amountCents must be more than 0, was " + amountCents);
        }
        if (tipCents < 0) {
            throw new IllegalArgumentException("tipCents can't be negative, was " + tipCents);
        }
        if (paymentType == null || paidAt == null) {
            throw new IllegalArgumentException("paymentType and paidAt are required.");
        }
        this.paymentId = paymentId;
        this.checkId = checkId;
        this.shiftId = shiftId;
        this.processedByEmployeeId = processedByEmployeeId;
        this.amountCents = amountCents;
        this.tipCents = tipCents;
        this.paymentType = paymentType;
        this.paidAt = paidAt;
    }

    public int getPaymentId() {
        return paymentId;
    }

    public int getCheckId() {
        return checkId;
    }

    /** @return the shift the payment was taken in; the report counts it there */
    public int getShiftId() {
        return shiftId;
    }

    public int getProcessedByEmployeeId() {
        return processedByEmployeeId;
    }

    /** @return the amount toward the check total, without the tip */
    public int getAmountCents() {
        return amountCents;
    }

    public int getTipCents() {
        return tipCents;
    }

    /** @return amount plus tip */
    public int getTotalChargedCents() {
        return amountCents + tipCents;
    }

    public PaymentType getPaymentType() {
        return paymentType;
    }

    public LocalDateTime getPaidAt() {
        return paidAt;
    }

    @Override
    public String toString() {
        return paymentType + " payment " + paymentId + " on check " + checkId + ": " + amountCents + " cents";
    }

    protected static void requirePositiveId(int value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + " must be a positive ID, was " + value);
        }
    }
}
