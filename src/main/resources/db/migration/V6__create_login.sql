-- The password once it has been changed in the app. There is only ever one row.
CREATE TABLE login (
    id            SMALLINT PRIMARY KEY CHECK (id = 1),
    password_hash TEXT NOT NULL,
    recovery_hash TEXT
);
