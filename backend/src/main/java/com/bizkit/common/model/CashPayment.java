package com.bizkit.common.model;

import java.time.LocalDateTime;

/**
 * A cash payment (CASH_PAYMENT). Change given is worked out, not stored:
 * amountTendered - amount - tip, as docs/api.md defines changeDueCents.
 */
public final class CashPayment extends Payment {

    private final int amountTenderedCents;

    public CashPayment(int paymentId, int checkId, int shiftId, int processedByEmployeeId,
                       int amountCents, int tipCents, LocalDateTime paidAt,
                       int amountTenderedCents) {
        super(paymentId, checkId, shiftId, processedByEmployeeId, amountCents, tipCents,
                PaymentType.CASH, paidAt);
        if (amountTenderedCents < amountCents + tipCents) {
            throw new IllegalArgumentException("Cash tendered (" + amountTenderedCents
                    + ") doesn't cover the amount plus tip (" + (amountCents + tipCents) + ").");
        }
        this.amountTenderedCents = amountTenderedCents;
    }

    public int getAmountTenderedCents() {
        return amountTenderedCents;
    }

    public int getChangeDueCents() {
        return amountTenderedCents - getAmountCents() - getTipCents();
    }
}
