-- An advance is money handed to a person, not to a site.
--
-- V19 hung it off a job because that is where it was recorded from: the site's
-- attendance tab. But a man is paid for his week, not for a site — he may have
-- worked on three of them — and whoever hands over the money is not deciding
-- which job it comes out of. Tying it to one made the site's figures claim
-- something they could not know, and made the same payment look like three
-- different ones when the week was split.
--
-- The amounts, dates, notes and who got them are all kept; only the job link
-- goes. SQLite cannot drop a column that carries a foreign key, so the table
-- is rebuilt without it.

CREATE TABLE employee_advance_new (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    employee_id   INTEGER NOT NULL,
    advance_date  TEXT    NOT NULL,
    amount        TEXT    NOT NULL,
    note          TEXT    NULL,
    CONSTRAINT fk_employee_advance_employee FOREIGN KEY (employee_id) REFERENCES employee (id) ON DELETE CASCADE
);

INSERT INTO employee_advance_new (id, employee_id, advance_date, amount, note)
SELECT id, employee_id, advance_date, amount, note
FROM employee_advance;

DROP TABLE employee_advance;
ALTER TABLE employee_advance_new RENAME TO employee_advance;

CREATE INDEX idx_employee_advance_employee_date ON employee_advance (employee_id, advance_date);
