-- GUEST_CHECK: one bill on a table. Named GUEST_CHECK because CHECK is a
-- reserved word in SQL. A table can hold several checks, and a check can
-- move between tables (tableId is updated when it does).
-- checkStatus is stored on purpose (see the denormalization table in the
-- design doc): O open, P paid, C closed (emptied by a move, or undone).
-- Level 4: points to DINING_TABLE, SERVER and SHIFT.
CREATE TABLE dbo.GUEST_CHECK (
    checkId       INT IDENTITY(1,1) NOT NULL,
    tableId       INT               NOT NULL,
    serverId      INT               NOT NULL,
    openedShiftId INT               NOT NULL,
    guestCount    INT               NOT NULL,
    checkStatus   CHAR(1)           NOT NULL CONSTRAINT DF_GUEST_CHECK_checkStatus DEFAULT ('O'),
    openedAt      DATETIME          NOT NULL,
    closedAt      DATETIME          NULL,

    CONSTRAINT PK_GUEST_CHECK PRIMARY KEY (checkId),
    CONSTRAINT FK_GUEST_CHECK_DINING_TABLE
        FOREIGN KEY (tableId) REFERENCES dbo.DINING_TABLE (tableId),
    CONSTRAINT FK_GUEST_CHECK_SERVER
        FOREIGN KEY (serverId) REFERENCES dbo.SERVER (employeeId),
    CONSTRAINT FK_GUEST_CHECK_SHIFT
        FOREIGN KEY (openedShiftId) REFERENCES dbo.SHIFT (shiftId),
    CONSTRAINT CK_GUEST_CHECK_guestCount CHECK (guestCount > 0),
    CONSTRAINT CK_GUEST_CHECK_checkStatus CHECK (checkStatus IN ('O', 'P', 'C')),
    -- An open check has no closing time; a paid or closed check has one.
    CONSTRAINT CK_GUEST_CHECK_closedAt_matches_status CHECK (
        (checkStatus = 'O' AND closedAt IS NULL)
        OR (checkStatus IN ('P', 'C') AND closedAt IS NOT NULL)
    ),
    CONSTRAINT CK_GUEST_CHECK_closedAt_after_openedAt CHECK (closedAt IS NULL OR closedAt >= openedAt)
);
