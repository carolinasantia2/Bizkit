package com.bizkit.common.model;

/**
 * Where a check is in its life. The API uses the names (OPEN, PAID, CLOSED);
 * the database stores the one-letter code in GUEST_CHECK.checkStatus.
 *
 * <p>CLOSED means the check was emptied by a move (or a split was undone). It
 * is kept, not deleted, because ITEM_TRANSFER rows still point to it.
 */
public enum CheckStatus {
    OPEN('O'),
    PAID('P'),
    CLOSED('C');

    private final char dbCode;

    CheckStatus(char dbCode) {
        this.dbCode = dbCode;
    }

    /** @return the letter stored in GUEST_CHECK.checkStatus */
    public char getDbCode() {
        return dbCode;
    }

    /** Converts the database letter back to a status. */
    public static CheckStatus fromDbCode(char code) {
        for (CheckStatus status : values()) {
            if (status.dbCode == code) {
                return status;
            }
        }
        throw new IllegalArgumentException("Unknown check status code '" + code + "'.");
    }
}
