-- What people type is now encrypted before it is saved (see Vault.java), so these columns hold
-- text the database can't read. It can't check lengths, dates or repeated names any more; the app does.
ALTER TABLE entries ALTER COLUMN data TYPE TEXT USING data::text;
ALTER TABLE goals   DROP CONSTRAINT goals_title_check;
ALTER TABLE areas   DROP CONSTRAINT areas_user_id_name_key;
ALTER TABLE profile ALTER COLUMN name TYPE TEXT;
ALTER TABLE profile ALTER COLUMN birthday TYPE TEXT USING birthday::text;
CREATE INDEX areas_by_user ON areas (user_id);

-- A known word, encrypted with the key. The app won't start with a different key.
CREATE TABLE key_check (
    id    SMALLINT PRIMARY KEY CHECK (id = 1),
    word  TEXT NOT NULL
);
