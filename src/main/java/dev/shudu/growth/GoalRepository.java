package dev.shudu.growth;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

public class GoalRepository {

    // Goals belong to a pillar, and the pillar's year belongs to a person
    private static final String MY_PILLARS =
            "SELECT p.id FROM pillars p JOIN years y ON y.id = p.year_id WHERE y.user_id = ?";

    private final DataSource dataSource;
    private final int userId;
    private final Vault.Words words;

    public GoalRepository(DataSource dataSource, int userId, Vault.Words words) {
        this.dataSource = dataSource;
        this.userId = userId;
        this.words = words;
    }

    // Every goal in a year's plan, except the ones you let go
    public List<Goal> findByYear(int year) throws SQLException {
        return find(year, false);
    }

    public List<Goal> findLetGo(int year) throws SQLException {
        return find(year, true);
    }

    private List<Goal> find(int year, boolean letGo) throws SQLException {
        String sql = """
                SELECT g.id, g.pillar_id, COALESCE(p.label, a.name) AS area, g.carried, g.month, g.title,
                       g.done_on IS NOT NULL AS done, g.dropped
                FROM goals g
                JOIN pillars p ON p.id = g.pillar_id
                JOIN areas a ON a.id = p.area_id
                JOIN years y ON y.id = p.year_id
                WHERE y.year = ? AND g.dropped = ? AND y.user_id = ?
                ORDER BY g.month, g.id
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, year);
            statement.setBoolean(2, letGo);
            statement.setInt(3, userId);

            List<Goal> goals = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    goals.add(new Goal(
                            rows.getInt("id"),
                            rows.getInt("pillar_id"),
                            words.open(rows.getString("area")),
                            rows.getObject("month", Integer.class),
                            words.open(rows.getString("title")),
                            rows.getBoolean("done"),
                            rows.getBoolean("dropped"),
                            rows.getBoolean("carried")));
                }
            }
            return goals;
        }
    }

    // Adds a goal and returns its new id
    public int add(GoalInput goal) throws SQLException {
        String sql = """
                INSERT INTO goals (pillar_id, month, title)
                SELECT id, ?, ? FROM pillars WHERE id = ? AND year_id IN (SELECT id FROM years WHERE user_id = ?)
                RETURNING id
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setObject(1, goal.month(), Types.INTEGER);
            statement.setString(2, words.lock(goal.title().strip()));
            statement.setInt(3, goal.pillarId());
            statement.setInt(4, userId);

            try (ResultSet row = statement.executeQuery()) {
                row.next();
                return row.getInt("id");
            }
        }
    }

    // Copies an unfinished goal into a later year, and marks the old one so it isn't asked about again
    public boolean carry(int id, Carry to) throws SQLException {
        String copy = """
                INSERT INTO goals (pillar_id, month, title)
                SELECT ?, ?, title FROM goals WHERE id = ? AND NOT carried AND pillar_id IN (%1$s)
                  AND ? IN (%1$s)
                """.formatted(MY_PILLARS);

        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(copy)) {
                statement.setInt(1, to.pillarId());
                statement.setObject(2, to.month());
                statement.setInt(3, id);
                statement.setInt(4, userId);
                statement.setInt(5, to.pillarId());
                statement.setInt(6, userId);
                if (statement.executeUpdate() == 0) {
                    return false;
                }
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE goals SET carried = TRUE WHERE id = ?")) {
                statement.setInt(1, id);
                statement.executeUpdate();
            }
            connection.commit();
            return true;
        }
    }

    // Changes a goal. Returns false if there is no goal with that id.
    public boolean update(int id, GoalInput goal) throws SQLException {
        String sql = """
                UPDATE goals
                SET pillar_id = ?,
                    month     = ?,
                    title     = ?,
                    done_on   = CASE WHEN ? THEN COALESCE(done_on, CURRENT_DATE) END,
                    dropped   = ?
                WHERE id = ? AND pillar_id IN (%1$s) AND ? IN (%1$s)
                """.formatted(MY_PILLARS);

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, goal.pillarId());
            statement.setObject(2, goal.month());
            statement.setString(3, words.lock(goal.title().strip()));
            statement.setBoolean(4, goal.done());
            statement.setBoolean(5, goal.dropped());
            statement.setInt(6, id);
            statement.setInt(7, userId);
            statement.setInt(8, goal.pillarId());
            statement.setInt(9, userId);
            return statement.executeUpdate() == 1;
        }
    }
}