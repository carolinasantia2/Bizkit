-- ============================================================
-- Test 5: checks and orders (demo states and rules FKs can't enforce)
-- ============================================================
-- 5a and 5b show the demo floor and should match the expected values in
-- the comments. 5c to 5f should return NO ROWS.
-- These are test queries only; the app never uses SQL for its report
-- logic (sorting and totals run in Java on our ADTs).

USE bizkit;
GO

-- 5a. Open and paid checks per table. Expected:
--   Table 1: 0 open, 1 paid      Table 5: 2 open, 0 paid
--   Table 2: 1 open, 0 paid      Table 8: 1 open, 0 paid
--   Table 3: 0 open, 1 paid      Tables 6 and 7: no checks
--   Table 4: 1 open, 0 paid
SELECT t.tableNumber,
       SUM(CASE WHEN c.checkStatus = 'O' THEN 1 ELSE 0 END) AS openChecks,
       SUM(CASE WHEN c.checkStatus = 'P' THEN 1 ELSE 0 END) AS paidChecks
FROM dbo.DINING_TABLE AS t
LEFT JOIN dbo.GUEST_CHECK AS c ON c.tableId = t.tableId
GROUP BY t.tableNumber
ORDER BY t.tableNumber;
GO

-- 5b. Each check's total: (item price + its add-ons) x quantity. Expected:
--   1: 20.00   2: 41.00   3: 50.00   4: 24.00   5: 30.00   6: 43.50   7: 14.00
SELECT c.checkId, t.tableNumber, c.checkStatus,
       SUM((oi.unitPrice + ISNULL(a.addOnTotal, 0)) * oi.quantity) AS checkTotal
FROM dbo.GUEST_CHECK AS c
JOIN dbo.DINING_TABLE AS t ON t.tableId = c.tableId
JOIN dbo.ORDER_ITEM AS oi ON oi.checkId = c.checkId
LEFT JOIN (
    SELECT orderItemId, SUM(addOnPrice) AS addOnTotal
    FROM dbo.ORDER_ITEM_ADD_ON
    GROUP BY orderItemId
) AS a ON a.orderItemId = oi.orderItemId
GROUP BY c.checkId, t.tableNumber, c.checkStatus
ORDER BY c.checkId;
GO

-- 5c. Positions in each course of each check run 0, 1, 2... with no gaps
-- or repeats. Any row is a course whose positions are broken.
SELECT checkId, courseId,
       COUNT(*) AS itemCount,
       MIN(positionInCourse) AS lowest,
       MAX(positionInCourse) AS highest,
       COUNT(DISTINCT positionInCourse) AS distinctPositions
FROM dbo.ORDER_ITEM
GROUP BY checkId, courseId
HAVING MIN(positionInCourse) <> 0
    OR MAX(positionInCourse) <> COUNT(*) - 1
    OR COUNT(DISTINCT positionInCourse) <> COUNT(*);
GO

-- 5d. Every add-on on an order line belongs to that line's menu item
-- (the add-on's parent in the menu tree is the item).
SELECT oia.orderItemId, oi.menuItemId, oia.addOnId, addOn.parentEntryId AS addOnBelongsTo
FROM dbo.ORDER_ITEM_ADD_ON AS oia
JOIN dbo.ORDER_ITEM AS oi ON oi.orderItemId = oia.orderItemId
JOIN dbo.MENU_ENTRY AS addOn ON addOn.entryId = oia.addOnId
WHERE addOn.parentEntryId <> oi.menuItemId;
GO

-- 5e. A paid check has only items that were sent to the kitchen.
SELECT c.checkId, oi.orderItemId, oi.itemStatus
FROM dbo.GUEST_CHECK AS c
JOIN dbo.ORDER_ITEM AS oi ON oi.checkId = c.checkId
WHERE c.checkStatus = 'P' AND oi.itemStatus <> 'S';
GO

-- 5f. The move history agrees with where items are now: each item's most
-- recent transfer ends on the item's current check and course. (Empty in
-- the seed; this matters once the demo has made moves.)
SELECT it.transferId, it.orderItemId, it.toCheckId, oi.checkId AS currentCheckId,
       it.toCourseId, oi.courseId AS currentCourseId
FROM dbo.ITEM_TRANSFER AS it
JOIN dbo.ORDER_ITEM AS oi ON oi.orderItemId = it.orderItemId
WHERE it.transferId = (
        SELECT MAX(latest.transferId)
        FROM dbo.ITEM_TRANSFER AS latest
        WHERE latest.orderItemId = it.orderItemId
      )
  AND (it.toCheckId <> oi.checkId OR it.toCourseId <> oi.courseId);
GO
