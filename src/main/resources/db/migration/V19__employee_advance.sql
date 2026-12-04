-- Money handed to a worker before payday. It is NOT a cost of its own: the
-- cost of labour is what the attendance sheet says was earned, and an advance
-- is part of that sum paid early. Recording it answers "what do I still owe
-- this man", which the attendance sheet alone cannot say.
CREATE TABLE employee_advance (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    job_id        INTEGER NOT NULL REFERENCES job (id) ON DELETE CASCADE,
    employee_id   INTEGER NOT NULL REFERENCES employee (id) ON DELETE CASCADE,
    advance_date  TEXT    NOT NULL,
    -- Money is stored as text everywhere in this schema (see BigDecimalToTextConverter).
    amount        TEXT    NOT NULL,
    note          TEXT    NULL
);

CREATE INDEX idx_employee_advance_job_date ON employee_advance (job_id, advance_date);
CREATE INDEX idx_employee_advance_employee_date ON employee_advance (employee_id, advance_date);
