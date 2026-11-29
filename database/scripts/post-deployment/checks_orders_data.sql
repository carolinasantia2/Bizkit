-- ============================================================
-- Seed 3: checks and orders (the demo floor at 11:20 on brunch)
-- ============================================================
-- Sets up the states the three demo scenarios start from. IDs and
-- totals match the examples in docs/api.md.
--
--   Check  Table  Server  Status  Total   Used for
--   1      1      Jordan  paid    20.00   shift report
--   2      3      Sam     paid    41.00   shift report
--   3      2      Maya    open    50.00   course-move demo (Caesar, parm, carbonara)
--   4      4      Jordan  open    24.00   auto-merge demo (one open check)
--   5      5      Sam     open    30.00   "choose a check" demo (Check 1)
--   6      5      Sam     open    43.50   "choose a check" demo (Check 2)
--   7      8      Maya    open    14.00   new order, nothing sent yet
--
-- Paid checks 1 and 2 total 61.00 together. Their PAYMENT rows come
-- from payments_data.sql (#13).
--
-- unitPrice is the item's own price; add-on prices are in
-- ORDER_ITEM_ADD_ON. Courses: 1 Apps, 2 Mains, 3 Dessert. Drinks have
-- no default course, so they sit in course 1. positionInCourse starts
-- at 0 in each course of each check.
-- ITEM_TRANSFER starts empty: the demo itself fills it.

SET XACT_ABORT ON;   -- any error rolls back the whole file
BEGIN TRANSACTION;

-- Checks (all opened in shift 1, Brunch)
SET IDENTITY_INSERT dbo.GUEST_CHECK ON;
INSERT INTO dbo.GUEST_CHECK (checkId, tableId, serverId, openedShiftId, guestCount, checkStatus, openedAt, closedAt) VALUES
    (1, 1, 1, 1, 2, 'P', '2026-12-04T09:45:00', '2026-12-04T10:40:00'),
    (2, 3, 3, 1, 2, 'P', '2026-12-04T10:00:00', '2026-12-04T11:00:00'),
    (3, 2, 2, 1, 3, 'O', '2026-12-04T11:05:00', NULL),
    (4, 4, 1, 1, 4, 'O', '2026-12-04T10:50:00', NULL),
    (5, 5, 3, 1, 2, 'O', '2026-12-04T11:10:00', NULL),
    (6, 5, 3, 1, 2, 'O', '2026-12-04T11:12:00', NULL),
    (7, 8, 2, 1, 1, 'O', '2026-12-04T11:20:00', NULL);
SET IDENTITY_INSERT dbo.GUEST_CHECK OFF;

-- Order lines
SET IDENTITY_INSERT dbo.ORDER_ITEM ON;
INSERT INTO dbo.ORDER_ITEM (orderItemId, checkId, menuItemId, courseId, quantity, unitPrice, positionInCourse, itemStatus, specialRequest, addedAt) VALUES
    -- Check 1 (Table 1, paid): Soda x2, Classic Burger + Bacon
    ( 1, 1, 40, 2, 1, 12.00, 0, 'S', NULL,          '2026-12-04T09:47:00'),
    ( 2, 1, 50, 1, 2,  3.00, 0, 'S', NULL,          '2026-12-04T09:47:00'),
    -- Check 2 (Table 3, paid): Wings, Lemonade, Salmon, Brownie + Ice cream
    ( 3, 2, 32, 2, 1, 19.00, 0, 'S', NULL,          '2026-12-04T10:02:00'),
    ( 4, 2, 22, 1, 1,  9.00, 0, 'S', NULL,          '2026-12-04T10:02:00'),
    ( 5, 2, 70, 3, 1,  7.00, 0, 'S', NULL,          '2026-12-04T10:30:00'),
    ( 6, 2, 51, 1, 1,  4.00, 1, 'S', NULL,          '2026-12-04T10:02:00'),
    -- Check 3 (Table 2): Caesar sent; chicken parm and carbonara held in Mains
    ( 7, 3, 21, 1, 1, 12.00, 0, 'S', NULL,          '2026-12-04T11:06:00'),
    ( 8, 3, 30, 2, 1, 19.50, 0, 'H', NULL,          '2026-12-04T11:06:00'),
    ( 9, 3, 31, 2, 1, 18.50, 1, 'H', 'No pepper',   '2026-12-04T11:06:00'),
    -- Check 4 (Table 4): Fries, Soda, Classic Burger + Cheese + Avocado
    (10, 4, 40, 2, 1, 12.00, 0, 'S', 'Medium rare', '2026-12-04T10:52:00'),
    (11, 4, 20, 1, 1,  5.00, 0, 'S', NULL,          '2026-12-04T10:52:00'),
    (12, 4, 50, 1, 1,  3.00, 1, 'S', NULL,          '2026-12-04T10:52:00'),
    -- Check 5 (Table 5, Check 1): Wings + Extra hot + Blue cheese dip, Veggie Burger, Brownie
    (13, 5, 22, 1, 1,  9.00, 0, 'S', NULL,          '2026-12-04T11:11:00'),
    (14, 5, 44, 2, 1, 13.00, 0, 'H', NULL,          '2026-12-04T11:11:00'),
    (15, 5, 70, 3, 1,  7.00, 0, 'H', NULL,          '2026-12-04T11:11:00'),
    -- Check 6 (Table 5, Check 2): Fries + Truffle oil, Lemonade, Carbonara, Classic Burger + Bacon
    (16, 6, 31, 2, 1, 18.50, 0, 'H', NULL,          '2026-12-04T11:13:00'),
    (17, 6, 40, 2, 1, 12.00, 1, 'H', NULL,          '2026-12-04T11:13:00'),
    (18, 6, 20, 1, 1,  5.00, 0, 'S', NULL,          '2026-12-04T11:13:00'),
    (19, 6, 51, 1, 1,  4.00, 1, 'S', NULL,          '2026-12-04T11:13:00'),
    -- Check 7 (Table 8): Soda and Avocado toast, both still held
    (20, 7, 50, 1, 1,  3.00, 0, 'H', NULL,          '2026-12-04T11:21:00'),
    (21, 7, 80, 1, 1, 11.00, 1, 'H', NULL,          '2026-12-04T11:21:00');
SET IDENTITY_INSERT dbo.ORDER_ITEM OFF;

-- Add-ons chosen on order lines, at their price when ordered
INSERT INTO dbo.ORDER_ITEM_ADD_ON (orderItemId, addOnId, addOnPrice) VALUES
    ( 1, 42, 2.00),   -- Bacon on check 1's burger
    ( 5, 71, 2.00),   -- Ice cream on check 2's brownie
    (10, 41, 1.50),   -- Cheese on check 4's burger
    (10, 43, 2.50),   -- Avocado on check 4's burger
    (13, 62, 0.00),   -- Extra hot on check 5's wings (free)
    (13, 63, 1.00),   -- Blue cheese dip on check 5's wings
    (17, 42, 2.00),   -- Bacon on check 6's burger
    (18, 60, 2.00);   -- Truffle oil on check 6's fries

COMMIT TRANSACTION;
