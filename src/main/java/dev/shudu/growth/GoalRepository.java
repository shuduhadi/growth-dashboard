package dev.shudu.growth;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

public class GoalRepository {

    private final DataSource dataSource;

    public GoalRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    // Every goal in a year's plan, except the ones you let go
    public List<Goal> findByYear(int year) throws SQLException {
        String sql = """
                SELECT g.id, g.pillar_id, a.name AS area, g.month, g.title,
                       g.done_on IS NOT NULL AS done, g.dropped
                FROM goals g
                JOIN pillars p ON p.id = g.pillar_id
                JOIN areas a ON a.id = p.area_id
                JOIN years y ON y.id = p.year_id
                WHERE y.year = ? AND NOT g.dropped
                ORDER BY g.month, g.id
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, year);

            List<Goal> goals = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    goals.add(new Goal(
                            rows.getInt("id"),
                            rows.getInt("pillar_id"),
                            rows.getString("area"),
                            rows.getObject("month", Integer.class),
                            rows.getString("title"),
                            rows.getBoolean("done"),
                            rows.getBoolean("dropped")));
                }
            }
            return goals;
        }
    }

    // Adds a goal and returns its new id
    public int add(GoalInput goal) throws SQLException {
        String sql = "INSERT INTO goals (pillar_id, month, title) VALUES (?, ?, ?) RETURNING id";

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, goal.pillarId());
            statement.setObject(2, goal.month());
            statement.setString(3, goal.title().strip());

            try (ResultSet row = statement.executeQuery()) {
                row.next();
                return row.getInt("id");
            }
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
                WHERE id = ?
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, goal.pillarId());
            statement.setObject(2, goal.month());
            statement.setString(3, goal.title().strip());
            statement.setBoolean(4, goal.done());
            statement.setBoolean(5, goal.dropped());
            statement.setInt(6, id);
            return statement.executeUpdate() == 1;
        }
    }
}