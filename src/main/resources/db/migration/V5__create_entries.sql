-- One row per thing you fill in: a task, a habit, a job application and so on.
-- kind says which, and data holds its fields. EntryKinds.java says what each kind may contain.
CREATE TABLE entries (
    id          INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    year_id     INT   NOT NULL REFERENCES years(id),
    kind        TEXT  NOT NULL,
    data        JSONB NOT NULL,
    position    INT   NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX entries_by_year_and_kind ON entries (year_id, kind);
