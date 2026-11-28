package com.bizkit.common.model;

/**
 * How a payment was tendered. The API uses the names (CARD, CASH, OTHER);
 * the database stores the one-letter discriminator in PAYMENT.paymentType.
 */
public enum PaymentType {
    CARD('R'),
    CASH('S'),
    OTHER('O');

    private final char dbCode;

    PaymentType(char dbCode) {
        this.dbCode = dbCode;
    }

    /** @return the letter stored in PAYMENT.paymentType */
    public char getDbCode() {
        return dbCode;
    }

    /** Converts the database letter back to a type. */
    public static PaymentType fromDbCode(char code) {
        for (PaymentType type : values()) {
            if (type.dbCode == code) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown payment type code '" + code + "'.");
    }
}
