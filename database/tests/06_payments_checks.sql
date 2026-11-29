-- ============================================================
-- Test 6: payments and shift close (rules FKs can't enforce)
-- ============================================================
-- 6a should match the expected values in its comment, and 6g should
-- return carryoverCount = 0. 6b to 6f should return NO ROWS.
-- These are test queries only; the app never uses SQL for its report
-- logic (sorting and totals run in Java on our ADTs).

USE bizkit;
GO

-- 6a. Payments on each paid check add up to the check total (tips not
-- included). Expected:
--   1: checkTotal 20.00, paidTotal 20.00, difference 0.00
--   2: checkTotal 41.00, paidTotal 41.00, difference 0.00
SELECT c.checkId, ct.checkTotal,
       ISNULL(p.paidTotal, 0) AS paidTotal,
       ct.checkTotal - ISNULL(p.paidTotal, 0) AS difference
FROM dbo.GUEST_CHECK AS c
JOIN (
    SELECT oi.checkId,
           SUM((oi.unitPrice + ISNULL(a.addOnTotal, 0)) * oi.quantity) AS checkTotal
    FROM dbo.ORDER_ITEM AS oi
    LEFT JOIN (
        SELECT orderItemId, SUM(addOnPrice) AS addOnTotal
        FROM dbo.ORDER_ITEM_ADD_ON
        GROUP BY orderItemId
    ) AS a ON a.orderItemId = oi.orderItemId
    GROUP BY oi.checkId
) AS ct ON ct.checkId = c.checkId
LEFT JOIN (
    SELECT checkId, SUM(amount) AS paidTotal
    FROM dbo.PAYMENT
    GROUP BY checkId
) AS p ON p.checkId = c.checkId
WHERE c.checkStatus = 'P'
ORDER BY c.checkId;
GO

-- 6b. No check has payments totalling more than its total.
SELECT p.checkId, SUM(p.amount) AS paidTotal, ct.checkTotal
FROM dbo.PAYMENT AS p
JOIN (
    SELECT oi.checkId,
           SUM((oi.unitPrice + ISNULL(a.addOnTotal, 0)) * oi.quantity) AS checkTotal
    FROM dbo.ORDER_ITEM AS oi
    LEFT JOIN (
        SELECT orderItemId, SUM(addOnPrice) AS addOnTotal
        FROM dbo.ORDER_ITEM_ADD_ON
        GROUP BY orderItemId
    ) AS a ON a.orderItemId = oi.orderItemId
    GROUP BY oi.checkId
) AS ct ON ct.checkId = p.checkId
GROUP BY p.checkId, ct.checkTotal
HAVING SUM(p.amount) > ct.checkTotal;
GO

-- 6c. Open checks have no payments.
SELECT c.checkId, p.paymentId, p.amount
FROM dbo.GUEST_CHECK AS c
JOIN dbo.PAYMENT AS p ON p.checkId = c.checkId
WHERE c.checkStatus = 'O';
GO

-- 6d. Each PAYMENT has exactly the subtype row its paymentType says:
-- R one CARD row, S one CASH row, O neither. (The subtype PK allows at
-- most one row per payment.)
SELECT p.paymentId, p.paymentType,
       CASE WHEN cd.paymentId IS NULL THEN 0 ELSE 1 END AS hasCardRow,
       CASE WHEN cs.paymentId IS NULL THEN 0 ELSE 1 END AS hasCashRow
FROM dbo.PAYMENT AS p
LEFT JOIN dbo.CARD_PAYMENT AS cd ON cd.paymentId = p.paymentId
LEFT JOIN dbo.CASH_PAYMENT AS cs ON cs.paymentId = p.paymentId
WHERE NOT (
       (p.paymentType = 'R' AND cd.paymentId IS NOT NULL AND cs.paymentId IS NULL)
    OR (p.paymentType = 'S' AND cs.paymentId IS NOT NULL AND cd.paymentId IS NULL)
    OR (p.paymentType = 'O' AND cd.paymentId IS NULL     AND cs.paymentId IS NULL)
);
GO

-- 6e. Cash tendered covers the amount plus the tip (change can't be negative).
SELECT p.paymentId, p.amount, p.tipAmount, cs.amountTendered
FROM dbo.CASH_PAYMENT AS cs
JOIN dbo.PAYMENT AS p ON p.paymentId = cs.paymentId
WHERE cs.amountTendered < p.amount + p.tipAmount;
GO

-- 6f. paidAt falls between the check's openedAt and closedAt.
SELECT p.paymentId, p.checkId, p.paidAt, c.openedAt, c.closedAt
FROM dbo.PAYMENT AS p
JOIN dbo.GUEST_CHECK AS c ON c.checkId = p.checkId
WHERE p.paidAt < c.openedAt
   OR c.closedAt IS NULL
   OR p.paidAt > c.closedAt;
GO

-- 6g. SHIFT_CARRYOVER is empty in the seed. Expected: carryoverCount = 0.
SELECT COUNT(*) AS carryoverCount
FROM dbo.SHIFT_CARRYOVER;
GO
