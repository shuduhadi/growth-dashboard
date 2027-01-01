-- Each person has an account. Person 1 runs the app, and everything saved before accounts existed is theirs.
CREATE TABLE users (
    id         INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    google_id  TEXT UNIQUE,  -- Google's own number for the person, which never changes. Empty for person 1.
    email      TEXT,
    joined_on  DATE NOT NULL DEFAULT CURRENT_DATE
);
INSERT INTO users DEFAULT VALUES;

-- The default only fills in the rows that are already here. After that, a row without a person is refused.
ALTER TABLE years     ADD COLUMN user_id INT NOT NULL DEFAULT 1 REFERENCES users(id);
ALTER TABLE areas     ADD COLUMN user_id INT NOT NULL DEFAULT 1 REFERENCES users(id);
ALTER TABLE check_ins ADD COLUMN user_id INT NOT NULL DEFAULT 1 REFERENCES users(id);
ALTER TABLE years     ALTER COLUMN user_id DROP DEFAULT;
ALTER TABLE areas     ALTER COLUMN user_id DROP DEFAULT;
ALTER TABLE check_ins ALTER COLUMN user_id DROP DEFAULT;

-- Two people can have the same year, area name or check-in day
ALTER TABLE years     DROP CONSTRAINT years_year_key,           ADD UNIQUE (user_id, year);
ALTER TABLE areas     DROP CONSTRAINT areas_name_key,           ADD UNIQUE (user_id, name);
ALTER TABLE check_ins DROP CONSTRAINT check_ins_check_date_key, ADD UNIQUE (user_id, check_date);

ALTER TABLE profile DROP CONSTRAINT profile_id_check;
ALTER TABLE profile RENAME COLUMN id TO user_id;
ALTER TABLE profile ADD FOREIGN KEY (user_id) REFERENCES users(id);

-- The login table stays as it is: only person 1 has a password, everyone else uses Google.

-- The link that lets new people join. There is at most one, so making a new one turns off the old one.
CREATE TABLE invite (
    id    SMALLINT PRIMARY KEY CHECK (id = 1),
    code  TEXT NOT NULL
);

-- Who wants a daily reminder on their phone, and when
CREATE TABLE reminders (
    user_id  INT PRIMARY KEY REFERENCES users(id),
    topic    TEXT NOT NULL,
    at       TIME NOT NULL,
    wanted   BOOLEAN NOT NULL DEFAULT TRUE,
    sent_on  DATE
);
