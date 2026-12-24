CREATE TABLE reflections (
    year_id     INT  NOT NULL REFERENCES years(id),
    month       INT  NOT NULL CHECK (month BETWEEN 1 AND 12),
    proud       TEXT,
    challenged  TEXT,
    learned     TEXT,
    focus       TEXT,
    PRIMARY KEY (year_id, month)
);

CREATE TABLE scores (
    pillar_id  INT NOT NULL REFERENCES pillars(id),
    month      INT NOT NULL CHECK (month BETWEEN 1 AND 12),
    score      INT NOT NULL CHECK (score BETWEEN 1 AND 5),
    PRIMARY KEY (pillar_id, month)
);
