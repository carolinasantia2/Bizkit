-- CARD_PAYMENT: subtype of PAYMENT (paymentType R).
-- Only the last four digits are stored; the full card number never is.
-- Level 6: points to PAYMENT.
CREATE TABLE dbo.CARD_PAYMENT (
    paymentId    INT         NOT NULL,
    cardLastFour CHAR(4)     NOT NULL,
    authCode     VARCHAR(12) NOT NULL,

    CONSTRAINT PK_CARD_PAYMENT PRIMARY KEY (paymentId),
    CONSTRAINT FK_CARD_PAYMENT_PAYMENT
        FOREIGN KEY (paymentId) REFERENCES dbo.PAYMENT (paymentId),
    -- Exactly four digits (CHAR pads short values with spaces, which fail this).
    CONSTRAINT CK_CARD_PAYMENT_cardLastFour CHECK (cardLastFour NOT LIKE '%[^0-9]%')
);
