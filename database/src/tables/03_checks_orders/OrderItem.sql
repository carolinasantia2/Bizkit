-- ORDER_ITEM: one line on a check (a menu item, in a course).
-- unitPrice is the item's own price when ordered, copied from
-- MENU_ITEM.basePrice so later menu changes don't affect past checks.
-- Add-on prices are stored separately in ORDER_ITEM_ADD_ON; the API's
-- unitPriceCents adds them together.
-- positionInCourse is the 0-based position within its course on the check,
-- the same number the List ADT uses; Undo puts items back by it.
-- itemStatus: H held, S sent to the kitchen.
-- Level 5: points to GUEST_CHECK, MENU_ITEM and COURSE.
CREATE TABLE dbo.ORDER_ITEM (
    orderItemId      INT IDENTITY(1,1) NOT NULL,
    checkId          INT               NOT NULL,
    menuItemId       INT               NOT NULL,
    courseId         INT               NOT NULL,
    quantity         INT               NOT NULL CONSTRAINT DF_ORDER_ITEM_quantity DEFAULT (1),
    unitPrice        DECIMAL(8,2)      NOT NULL,
    positionInCourse INT               NOT NULL,
    itemStatus       CHAR(1)           NOT NULL CONSTRAINT DF_ORDER_ITEM_itemStatus DEFAULT ('H'),
    specialRequest   VARCHAR(120)      NULL,
    addedAt          DATETIME          NOT NULL,

    CONSTRAINT PK_ORDER_ITEM PRIMARY KEY (orderItemId),
    CONSTRAINT FK_ORDER_ITEM_GUEST_CHECK
        FOREIGN KEY (checkId) REFERENCES dbo.GUEST_CHECK (checkId),
    CONSTRAINT FK_ORDER_ITEM_MENU_ITEM
        FOREIGN KEY (menuItemId) REFERENCES dbo.MENU_ITEM (entryId),
    CONSTRAINT FK_ORDER_ITEM_COURSE
        FOREIGN KEY (courseId) REFERENCES dbo.COURSE (courseId),
    CONSTRAINT CK_ORDER_ITEM_quantity CHECK (quantity > 0),
    CONSTRAINT CK_ORDER_ITEM_unitPrice CHECK (unitPrice >= 0),
    CONSTRAINT CK_ORDER_ITEM_positionInCourse CHECK (positionInCourse >= 0),
    CONSTRAINT CK_ORDER_ITEM_itemStatus CHECK (itemStatus IN ('H', 'S'))
    -- No unique key on (checkId, courseId, positionInCourse): a multi-select
    -- move renumbers positions one row at a time, which would briefly create
    -- duplicates. tests/05_checks_orders_checks.sql checks the final state.
);
