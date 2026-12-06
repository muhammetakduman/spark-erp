-- Money handed to a worker comes in two kinds, and they are not the same thing.
--
-- An advance is paid early, against days not yet settled. A wage payment is
-- the settlement itself. Both reduce what is owed by exactly the same amount,
-- which is why one table holds them — but recording a month's wages as an
-- "avans" made the two indistinguishable afterwards, so "how much have I
-- advanced this man" could not be answered once he had been paid.
--
-- Everything already recorded was an advance, so that is what it becomes.
-- The table is renamed with it: it is no longer a table of advances.

CREATE TABLE employee_payment (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    employee_id   INTEGER NOT NULL,
    payment_date  TEXT    NOT NULL,
    amount        TEXT    NOT NULL,
    kind          TEXT    NOT NULL,
    note          TEXT    NULL,
    CONSTRAINT fk_employee_payment_employee FOREIGN KEY (employee_id) REFERENCES employee (id) ON DELETE CASCADE
);

INSERT INTO employee_payment (id, employee_id, payment_date, amount, kind, note)
SELECT id, employee_id, advance_date, amount, 'ADVANCE', note
FROM employee_advance;

DROP TABLE employee_advance;

CREATE INDEX idx_employee_payment_employee_date ON employee_payment (employee_id, payment_date);
