-- ITEM_TRANSFER: history of item moves between courses, checks and tables.
-- One row per item per move. A course move has fromCheckId = toCheckId;
-- a move to another table or a split changes the check (and the table is
-- the target check's table). Undoing a move writes a reversing row, so the
-- history stays complete. The "Merged from Table 2" tags come from here.
-- Level 6: points to ORDER_ITEM, GUEST_CHECK (twice), COURSE (twice) and EMPLOYEE.
CREATE TABLE dbo.ITEM_TRANSFER (
    transferId    INT IDENTITY(1,1) NOT NULL,
    orderItemId   INT               NOT NULL,
    fromCheckId   INT               NOT NULL,
    toCheckId     INT               NOT NULL,
    fromCourseId  INT               NOT NULL,
    toCourseId    INT               NOT NULL,
    employeeId    INT               NOT NULL,
    transferredAt DATETIME          NOT NULL,

    CONSTRAINT PK_ITEM_TRANSFER PRIMARY KEY (transferId),
    CONSTRAINT FK_ITEM_TRANSFER_ORDER_ITEM
        FOREIGN KEY (orderItemId) REFERENCES dbo.ORDER_ITEM (orderItemId),
    CONSTRAINT FK_ITEM_TRANSFER_from_check
        FOREIGN KEY (fromCheckId) REFERENCES dbo.GUEST_CHECK (checkId),
    CONSTRAINT FK_ITEM_TRANSFER_to_check
        FOREIGN KEY (toCheckId) REFERENCES dbo.GUEST_CHECK (checkId),
    CONSTRAINT FK_ITEM_TRANSFER_from_course
        FOREIGN KEY (fromCourseId) REFERENCES dbo.COURSE (courseId),
    CONSTRAINT FK_ITEM_TRANSFER_to_course
        FOREIGN KEY (toCourseId) REFERENCES dbo.COURSE (courseId),
    CONSTRAINT FK_ITEM_TRANSFER_EMPLOYEE
        FOREIGN KEY (employeeId) REFERENCES dbo.EMPLOYEE (employeeId),
    -- A transfer must change something: the check, the course, or both.
    CONSTRAINT CK_ITEM_TRANSFER_changes_something CHECK (
        fromCheckId <> toCheckId OR fromCourseId <> toCourseId
    )
);
