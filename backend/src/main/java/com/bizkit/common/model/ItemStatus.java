package com.bizkit.common.model;

/**
 * Whether an order item has gone to the kitchen. The API uses the names
 * (HELD, SENT); the database stores the letter in ORDER_ITEM.itemStatus.
 */
public enum ItemStatus {
    HELD('H'),
    SENT('S');

    private final char dbCode;

    ItemStatus(char dbCode) {
        this.dbCode = dbCode;
    }

    /** @return the letter stored in ORDER_ITEM.itemStatus */
    public char getDbCode() {
        return dbCode;
    }

    /** Converts the database letter back to a status. */
    public static ItemStatus fromDbCode(char code) {
        for (ItemStatus status : values()) {
            if (status.dbCode == code) {
                return status;
            }
        }
        throw new IllegalArgumentException("Unknown item status code '" + code + "'.");
    }
}
