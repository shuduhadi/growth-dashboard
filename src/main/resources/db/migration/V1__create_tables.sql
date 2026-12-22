CREATE TABLE years (
    id         INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    year       INT  NOT NULL UNIQUE,
    title      TEXT NOT NULL,
    principle  TEXT
);

CREATE TABLE areas (
    id    INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name  TEXT NOT NULL UNIQUE
);

CREATE TABLE pillars (
    id        INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    year_id   INT  NOT NULL REFERENCES years(id),
    area_id   INT  NOT NULL REFERENCES areas(id),
    name      TEXT NOT NULL,
    position  INT  NOT NULL,
    UNIQUE (year_id, area_id)
);

CREATE TABLE check_ins (
    id           INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    check_date   DATE    NOT NULL UNIQUE,
    devotional   BOOLEAN NOT NULL DEFAULT FALSE,
    pillar_id    INT REFERENCES pillars(id),
    minutes      INT     NOT NULL DEFAULT 0 CHECK (minutes BETWEEN 0 AND 1440),
    note         TEXT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
