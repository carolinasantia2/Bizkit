package com.bizkit.common.model;

import java.time.LocalDateTime;

/** A card payment (CARD_PAYMENT). Only the last four digits are ever stored. */
public final class CardPayment extends Payment {

    private final String cardLastFour;
    private final String authCode;

    public CardPayment(int paymentId, int checkId, int shiftId, int processedByEmployeeId,
                       int amountCents, int tipCents, LocalDateTime paidAt,
                       String cardLastFour, String authCode) {
        super(paymentId, checkId, shiftId, processedByEmployeeId, amountCents, tipCents,
                PaymentType.CARD, paidAt);
        if (cardLastFour == null || cardLastFour.length() != 4) {
            throw new IllegalArgumentException("cardLastFour must be exactly 4 digits.");
        }
        for (int i = 0; i < 4; i++) {
            if (!Character.isDigit(cardLastFour.charAt(i))) {
                throw new IllegalArgumentException("cardLastFour must contain digits only.");
            }
        }
        if (authCode == null || authCode.isBlank() || authCode.length() > 12) {
            throw new IllegalArgumentException("authCode is required, up to 12 characters.");
        }
        this.cardLastFour = cardLastFour;
        this.authCode = authCode;
    }

    public String getCardLastFour() {
        return cardLastFour;
    }

    public String getAuthCode() {
        return authCode;
    }
}
