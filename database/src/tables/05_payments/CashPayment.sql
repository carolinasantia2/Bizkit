-- CASH_PAYMENT: subtype of PAYMENT (paymentType S).
-- amountTendered is what the guest handed over. Change given is derived
-- (amountTendered - amount - tipAmount), not stored.
-- Level 6: points to PAYMENT.
CREATE TABLE dbo.CASH_PAYMENT (
    paymentId      INT          NOT NULL,
    amountTendered DECIMAL(8,2) NOT NULL,

    CONSTRAINT PK_CASH_PAYMENT PRIMARY KEY (paymentId),
    CONSTRAINT FK_CASH_PAYMENT_PAYMENT
        FOREIGN KEY (paymentId) REFERENCES dbo.PAYMENT (paymentId),
    CONSTRAINT CK_CASH_PAYMENT_amountTendered CHECK (amountTendered > 0)
);
