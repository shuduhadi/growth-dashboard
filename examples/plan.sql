-- An example plan, so you can try the app. Change the year, title and names to suit you.
BEGIN;

INSERT INTO years (year, title, principle)
VALUES (2027, 'My year', 'Small steps, most days.');

INSERT INTO areas (name) VALUES ('Faith'), ('Learning'), ('Career'), ('Money'), ('Health');

INSERT INTO pillars (year_id, area_id, name, position)
SELECT y.id, a.id, p.name, p.position
FROM (VALUES
    ('Faith',    'Daily quiet time',      1),
    ('Learning', 'Read and study',        2),
    ('Career',   'Build and apply',       3),
    ('Money',    'Budget and save',       4),
    ('Health',   'Move and sleep well',   5)
) AS p(area, name, position)
JOIN areas a ON a.name = p.area
JOIN years y ON y.year = 2027;

COMMIT;
