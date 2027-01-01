-- Who the app is for. There is only ever one row.
CREATE TABLE profile (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    name VARCHAR(40) NOT NULL,
    birthday DATE
);
