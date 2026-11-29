-- SHIFT_CARRYOVER: an open check carried out of a shift when it closed.
-- shiftId is the shift the check was carried out of. A check can be
-- carried out of several shifts, but only once per shift, so the key is
-- the two foreign keys together. The check itself stays open, unchanged.
-- Empty in the seed: closing a shift in the demo writes these rows.
-- Level 5: points to SHIFT, GUEST_CHECK and EMPLOYEE.
CREATE TABLE dbo.SHIFT_CARRYOVER (
    shiftId               INT      NOT NULL,
    checkId               INT      NOT NULL,
    confirmedByEmployeeId INT      NOT NULL,
    carriedAt             DATETIME NOT NULL,

    CONSTRAINT PK_SHIFT_CARRYOVER PRIMARY KEY (shiftId, checkId),
    CONSTRAINT FK_SHIFT_CARRYOVER_SHIFT
        FOREIGN KEY (shiftId) REFERENCES dbo.SHIFT (shiftId),
    CONSTRAINT FK_SHIFT_CARRYOVER_GUEST_CHECK
        FOREIGN KEY (checkId) REFERENCES dbo.GUEST_CHECK (checkId),
    CONSTRAINT FK_SHIFT_CARRYOVER_EMPLOYEE
        FOREIGN KEY (confirmedByEmployeeId) REFERENCES dbo.EMPLOYEE (employeeId)
);
