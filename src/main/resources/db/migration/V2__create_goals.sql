CREATE TABLE goals (
    id          INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    pillar_id   INT     NOT NULL REFERENCES pillars(id),
    month       INT     CHECK (month BETWEEN 1 AND 12),  -- empty means the whole year
    title       TEXT    NOT NULL CHECK (length(title) BETWEEN 1 AND 200),
    done_on     DATE,
    dropped     BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);