package dev.shudu.growth;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

public class YearRepository {

    private final DataSource dataSource;
    private final int userId;

    public YearRepository(DataSource dataSource, int userId) {
        this.dataSource = dataSource;
        this.userId = userId;
    }

    public List<Integer> all() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT year FROM years WHERE user_id = ? ORDER BY year")) {

            statement.setInt(1, userId);
            List<Integer> years = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    years.add(rows.getInt("year"));
                }
            }
            return years;
        }
    }

    // One year with its four quarters
    public Optional<Year> find(int year) throws SQLException {
        String sql = """
                SELECT y.title, y.principle, y.vision, y.mission, y.letter, q.quarter, q.theme, q.focus
                FROM years y
                LEFT JOIN quarters q ON q.year_id = y.id
                WHERE y.year = ? AND y.user_id = ?
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, year);
            statement.setInt(2, userId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    return Optional.empty();
                }
                String title = rows.getString("title");
                String principle = rows.getString("principle");
                String vision = rows.getString("vision");
                String mission = rows.getString("mission");
                String letter = rows.getString("letter");

                List<Quarter> quarters = new ArrayList<>();
                for (int i = 0; i < 4; i++) {
                    quarters.add(new Quarter(null, null));
                }
                do {
                    int quarter = rows.getInt("quarter");
                    if (quarter > 0) {
                        quarters.set(quarter - 1, new Quarter(rows.getString("theme"), rows.getString("focus")));
                    }
                } while (rows.next());

                return Optional.of(new Year(year, title, principle, vision, mission, letter, quarters));
            }
        }
    }

    // Saves the words and quarters of a year that exists
    public void save(int year, Year changes) throws SQLException {
        String words = """
                UPDATE years SET title = ?, principle = ?, vision = ?, mission = ?, letter = ?
                WHERE year = ? AND user_id = ?
                """;
        String quarter = """
                INSERT INTO quarters (year_id, quarter, theme, focus)
                SELECT id, ?, ?, ? FROM years WHERE year = ? AND user_id = ?
                ON CONFLICT (year_id, quarter) DO UPDATE SET theme = EXCLUDED.theme, focus = EXCLUDED.focus
                """;

        // Both happen, or neither does. Closing without a commit rolls back.
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(words)) {
                statement.setString(1, changes.title() == null ? "" : changes.title());
                statement.setString(2, changes.principle());
                statement.setString(3, changes.vision());
                statement.setString(4, changes.mission());
                statement.setString(5, changes.letter());
                statement.setInt(6, year);
                statement.setInt(7, userId);
                statement.executeUpdate();
            }
            try (PreparedStatement statement = connection.prepareStatement(quarter)) {
                for (int i = 0; i < changes.quarters().size(); i++) {
                    statement.setInt(1, i + 1);
                    statement.setString(2, changes.quarters().get(i).theme());
                    statement.setString(3, changes.quarters().get(i).focus());
                    statement.setInt(4, year);
                    statement.setInt(5, userId);
                    statement.executeUpdate();
                }
            }
            connection.commit();
        }
    }

    // Starts a year, bringing over only what was asked for. Returns false if it already has a plan.
    // What you filled in (check-ins, scores, reflections, the letter) never comes over.
    public boolean create(NewYear request) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);

            if (run(connection, """
                    INSERT INTO years (year, user_id, title) VALUES (?, ?, '') ON CONFLICT (user_id, year) DO NOTHING
                    """, request.year(), userId) == 0) {
                connection.rollback();
                return false;
            }
            if (request.from() != null) {
                copy(connection, request);
            }
            connection.commit();
            return true;
        }
    }

    private void copy(Connection connection, NewYear request) throws SQLException {
        int from = request.from();
        int to = request.year();

        if (request.words()) {
            run(connection, """
                    UPDATE years new
                    SET title = replace(old.title, old.year::text, new.year::text),
                        principle = old.principle, vision = old.vision, mission = old.mission
                    FROM years old
                    WHERE old.year = ? AND new.year = ? AND old.user_id = ? AND new.user_id = old.user_id
                    """, from, to, userId);
        }
        if (request.areas()) {
            run(connection, """
                    INSERT INTO pillars (year_id, area_id, name, position, label)
                    SELECT new.id, p.area_id, p.name, p.position, p.label
                    FROM pillars p
                    JOIN years old ON old.id = p.year_id
                    CROSS JOIN years new
                    WHERE old.year = ? AND new.year = ? AND old.user_id = ? AND new.user_id = old.user_id AND NOT p.removed
                    """, from, to, userId);
        }
        if (request.schedule()) {
            copyEntries(connection, request, "weekday");
        }
        if (request.habits()) {
            copyEntries(connection, request, "habit", "done");
        }
        if (request.categories()) {
            copyEntries(connection, request, "category", "budget");
        }
        // A goal needs an area, so this only finds one when the areas came over too.
        // They arrive as goals for the whole year, ready to be moved to a month.
        if (request.areas() && request.goals()) {
            run(connection, """
                    INSERT INTO goals (pillar_id, title)
                    SELECT np.id, g.title
                    FROM goals g
                    JOIN pillars op ON op.id = g.pillar_id
                    JOIN years old ON old.id = op.year_id
                    JOIN pillars np ON np.area_id = op.area_id
                    JOIN years new ON new.id = np.year_id
                    WHERE old.year = ? AND new.year = ? AND old.user_id = ? AND new.user_id = old.user_id AND g.done_on IS NULL AND NOT g.dropped AND NOT g.carried
                    ORDER BY g.id
                    """, from, to, userId);
            run(connection, """
                    UPDATE goals g SET carried = TRUE
                    FROM pillars op
                    JOIN years old ON old.id = op.year_id
                    JOIN pillars np ON np.area_id = op.area_id
                    JOIN years new ON new.id = np.year_id
                    WHERE g.pillar_id = op.id AND old.year = ? AND new.year = ?
                      AND old.user_id = ? AND new.user_id = old.user_id
                      AND g.done_on IS NULL AND NOT g.dropped
                    """, from, to, userId);
        }
    }

    // Copies one kind of list. Fields named in drop are left behind.
    private void copyEntries(Connection connection, NewYear request, String kind, String... drop)
            throws SQLException {
        String sql = """
                INSERT INTO entries (year_id, kind, data, position)
                SELECT new.id, e.kind, e.data - ?::text[], e.position
                FROM entries e
                JOIN years old ON old.id = e.year_id
                CROSS JOIN years new
                WHERE e.kind = ? AND old.year = ? AND new.year = ?
                  AND old.user_id = ? AND new.user_id = old.user_id
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setArray(1, connection.createArrayOf("text", drop));
            statement.setString(2, kind);
            statement.setInt(3, request.from());
            statement.setInt(4, request.year());
            statement.setInt(5, userId);
            statement.executeUpdate();
        }
    }

    // Runs one statement whose placeholders are all whole numbers
    private static int run(Connection connection, String sql, int... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                statement.setInt(i + 1, values[i]);
            }
            return statement.executeUpdate();
        }
    }
}
