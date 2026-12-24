-- Everything added here belongs to one year
ALTER TABLE years ADD COLUMN vision  TEXT;
ALTER TABLE years ADD COLUMN mission TEXT;
ALTER TABLE years ADD COLUMN letter  TEXT;

-- label is what an area is called this year, if it was renamed.
-- A removed area is hidden, so its check-ins and goals are kept.
ALTER TABLE pillars ADD COLUMN label   TEXT;
ALTER TABLE pillars ADD COLUMN removed BOOLEAN NOT NULL DEFAULT FALSE;

-- A goal that was carried into a later year
ALTER TABLE goals ADD COLUMN carried BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE quarters (
    year_id  INT  NOT NULL REFERENCES years(id),
    quarter  INT  NOT NULL CHECK (quarter BETWEEN 1 AND 4),
    theme    TEXT,
    focus    TEXT,
    PRIMARY KEY (year_id, quarter)
);
