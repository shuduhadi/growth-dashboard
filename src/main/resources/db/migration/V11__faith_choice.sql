-- Whether someone wants the devotional and the Faith page. Everyone had them before, so they stay on.
ALTER TABLE profile ADD COLUMN faith BOOLEAN NOT NULL DEFAULT TRUE;
