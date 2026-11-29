-- PAYMENT: one payment toward a check. Supertype of CARD_PAYMENT and
-- CASH_PAYMENT.
-- Hierarchy: disjoint (a payment is one type), partial (OTHER has no subtype).
-- paymentType is the discriminator: R card, S cash, O other. It must match
-- the subtype rows (checked by tests/06_payments_checks.sql).
-- shiftId is the shift the payment was taken in, so a check carried into
-- the next shift is reported where it was paid. amount excludes the tip.
-- Level 5: points to GUEST_CHECK, SHIFT and EMPLOYEE.
CREATE TABLE dbo.PAYMENT (
    paymentId             INT IDENTITY(1,1) NOT NULL,
    checkId               INT               NOT NULL,
    shiftId               INT               NOT NULL,
    processedByEmployeeId INT               NOT NULL,
    amount                DECIMAL(8,2)      NOT NULL,
    tipAmount             DECIMAL(8,2)      NOT NULL CONSTRAINT DF_PAYMENT_tipAmount DEFAULT (0),
    paymentType           CHAR(1)           NOT NULL,
    paidAt                DATETIME          NOT NULL,

    CONSTRAINT PK_PAYMENT PRIMARY KEY (paymentId),
    CONSTRAINT FK_PAYMENT_GUEST_CHECK
        FOREIGN KEY (checkId) REFERENCES dbo.GUEST_CHECK (checkId),
    CONSTRAINT FK_PAYMENT_SHIFT
        FOREIGN KEY (shiftId) REFERENCES dbo.SHIFT (shiftId),
    CONSTRAINT FK_PAYMENT_EMPLOYEE
        FOREIGN KEY (processedByEmployeeId) REFERENCES dbo.EMPLOYEE (employeeId),
    CONSTRAINT CK_PAYMENT_amount CHECK (amount > 0),
    CONSTRAINT CK_PAYMENT_tipAmount CHECK (tipAmount >= 0),
    CONSTRAINT CK_PAYMENT_paymentType CHECK (paymentType IN ('R', 'S', 'O'))
);
