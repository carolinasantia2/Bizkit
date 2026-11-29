-- ORDER_ITEM_ADD_ON: which add-ons were chosen on an order line.
-- Associative entity between ORDER_ITEM and ADD_ON, so its key is the two
-- foreign keys together. addOnPrice is the add-on's price when ordered.
-- That the add-on belongs to the line's menu item is checked by
-- tests/05_checks_orders_checks.sql (a foreign key can't express it).
-- Level 6: points to ORDER_ITEM and ADD_ON.
CREATE TABLE dbo.ORDER_ITEM_ADD_ON (
    orderItemId INT          NOT NULL,
    addOnId     INT          NOT NULL,
    addOnPrice  DECIMAL(8,2) NOT NULL,

    CONSTRAINT PK_ORDER_ITEM_ADD_ON PRIMARY KEY (orderItemId, addOnId),
    CONSTRAINT FK_ORDER_ITEM_ADD_ON_ORDER_ITEM
        FOREIGN KEY (orderItemId) REFERENCES dbo.ORDER_ITEM (orderItemId),
    CONSTRAINT FK_ORDER_ITEM_ADD_ON_ADD_ON
        FOREIGN KEY (addOnId) REFERENCES dbo.ADD_ON (entryId),
    CONSTRAINT CK_ORDER_ITEM_ADD_ON_addOnPrice CHECK (addOnPrice >= 0)
);
