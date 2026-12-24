package dev.shudu.growth;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;

public class ReflectionRepository {

    private final DataSource dataSource;

    public ReflectionRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    // A month's answers and scores. Empty if nothing is written yet.
    public Reflection find(int year, int month) throws SQLException {
        String answers = """
                SELECT r.proud, r.challenged, r.learned, r.focus
                FROM reflections r
                JOIN years y ON y.id = r.year_id
                WHERE y.year = ? AND r.month = ?
                """;

        Map<Integer, Integer> scores = new LinkedHashMap<>();
        for (Score score : scoresForYear(year)) {
            if (score.month() == month) {
                scores.put(score.pillarId(), score.score());
            }
        }

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(answers)) {

            statement.setInt(1, year);
            statement.setInt(2, month);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) {
                    return new Reflection(null, null, null, null, scores);
                }
                return new Reflection(row.getString("proud"), row.getString("challenged"),
                        row.getString("learned"), row.getString("focus"), scores);
            }
        }
    }

    public List<Score> scoresForYear(int year) throws SQLException {
        String sql = """
                SELECT s.pillar_id, s.month, s.score
                FROM scores s
                JOIN pillars p ON p.id = s.pillar_id
                JOIN years y ON y.id = p.year_id
                WHERE y.year = ?
                ORDER BY s.month, p.position
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, year);
            List<Score> scores = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    scores.add(new Score(rows.getInt("pillar_id"), rows.getInt("month"), rows.getInt("score")));
                }
            }
            return scores;
        }
    }

    public void save(int year, int month, Reflection reflection) throws SQLException {
        String answers = """
                INSERT INTO reflections (year_id, month, proud, challenged, learned, focus)
                SELECT id, ?, ?, ?, ?, ? FROM years WHERE year = ?
                ON CONFLICT (year_id, month) DO UPDATE SET
                    proud      = EXCLUDED.proud,
                    challenged = EXCLUDED.challenged,
                    learned    = EXCLUDED.learned,
                    focus      = EXCLUDED.focus
                """;
        String score = """
                INSERT INTO scores (pillar_id, month, score) VALUES (?, ?, ?)
                ON CONFLICT (pillar_id, month) DO UPDATE SET score = EXCLUDED.score
                """;

        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(answers)) {
                statement.setInt(1, month);
                statement.setString(2, reflection.proud());
                statement.setString(3, reflection.challenged());
                statement.setString(4, reflection.learned());
                statement.setString(5, reflection.focus());
                statement.setInt(6, year);
                statement.executeUpdate();
            }
            try (PreparedStatement statement = connection.prepareStatement(score)) {
                for (Map.Entry<Integer, Integer> entry : reflection.scores().entrySet()) {
                    statement.setInt(1, entry.getKey());
                    statement.setInt(2, month);
                    statement.setInt(3, entry.getValue());
                    statement.executeUpdate();
                }
            }
            connection.commit();
        }
    }
}
