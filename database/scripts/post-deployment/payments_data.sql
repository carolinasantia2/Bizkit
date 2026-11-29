-- ============================================================
-- Seed 4: payments for the paid checks (shift report demo)
-- ============================================================
-- Pays checks 1 and 2 from checks_orders_data.sql in full, in shift 1.
-- Each payment is processed by the check's server, and paidAt is the
-- check's closedAt. amount equals the check total; tips are extra.
--
--   Payment  Check  Table  Server  Type  Amount  Tip   Detail
--   1        1      1      Jordan  card  20.00   3.00  ...4242, auth A1B2C3
--   2        2      3      Sam     cash  41.00   4.00  tendered 50.00, change 5.00
--
-- Paid total for the shift: 61.00 (tips 7.00, not included).
-- SHIFT_CARRYOVER starts empty: closing the shift in the demo fills it.

SET XACT_ABORT ON;   -- any error rolls back the whole file
BEGIN TRANSACTION;

-- Payments (R card, S cash, O other), each followed by its subtype row
SET IDENTITY_INSERT dbo.PAYMENT ON;
INSERT INTO dbo.PAYMENT (paymentId, checkId, shiftId, processedByEmployeeId, amount, tipAmount, paymentType, paidAt) VALUES
    (1, 1, 1, 1, 20.00, 3.00, 'R', '2026-12-04T10:40:00');
INSERT INTO dbo.CARD_PAYMENT (paymentId, cardLastFour, authCode) VALUES
    (1, '4242', 'A1B2C3');

INSERT INTO dbo.PAYMENT (paymentId, checkId, shiftId, processedByEmployeeId, amount, tipAmount, paymentType, paidAt) VALUES
    (2, 2, 1, 3, 41.00, 4.00, 'S', '2026-12-04T11:00:00');
INSERT INTO dbo.CASH_PAYMENT (paymentId, amountTendered) VALUES
    (2, 50.00);
SET IDENTITY_INSERT dbo.PAYMENT OFF;

COMMIT TRANSACTION;
