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
    private final int userId;
    private final Vault.Words words;

    public ReflectionRepository(DataSource dataSource, int userId, Vault.Words words) {
        this.dataSource = dataSource;
        this.userId = userId;
        this.words = words;
    }

    // A month's answers and scores. Empty if nothing is written yet.
    public Reflection find(int year, int month) throws SQLException {
        String answers = """
                SELECT r.proud, r.challenged, r.learned, r.focus
                FROM reflections r
                JOIN years y ON y.id = r.year_id
                WHERE y.year = ? AND r.month = ? AND y.user_id = ?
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
            statement.setInt(3, userId);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) {
                    return new Reflection(null, null, null, null, scores);
                }
                return new Reflection(words.open(row.getString("proud")), words.open(row.getString("challenged")),
                        words.open(row.getString("learned")), words.open(row.getString("focus")), scores);
            }
        }
    }

    public List<Score> scoresForYear(int year) throws SQLException {
        String sql = """
                SELECT s.pillar_id, s.month, s.score
                FROM scores s
                JOIN pillars p ON p.id = s.pillar_id
                JOIN years y ON y.id = p.year_id
                WHERE y.year = ? AND y.user_id = ?
                ORDER BY s.month, p.position
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, year);
            statement.setInt(2, userId);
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
                SELECT id, ?, ?, ?, ?, ? FROM years WHERE year = ? AND user_id = ?
                ON CONFLICT (year_id, month) DO UPDATE SET
                    proud      = EXCLUDED.proud,
                    challenged = EXCLUDED.challenged,
                    learned    = EXCLUDED.learned,
                    focus      = EXCLUDED.focus
                """;
        String score = """
                INSERT INTO scores (pillar_id, month, score)
                SELECT p.id, ?, ? FROM pillars p JOIN years y ON y.id = p.year_id WHERE p.id = ? AND y.user_id = ?
                ON CONFLICT (pillar_id, month) DO UPDATE SET score = EXCLUDED.score
                """;

        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(answers)) {
                statement.setInt(1, month);
                statement.setString(2, words.lock(reflection.proud()));
                statement.setString(3, words.lock(reflection.challenged()));
                statement.setString(4, words.lock(reflection.learned()));
                statement.setString(5, words.lock(reflection.focus()));
                statement.setInt(6, year);
                statement.setInt(7, userId);
                statement.executeUpdate();
            }
            try (PreparedStatement statement = connection.prepareStatement(score)) {
                for (Map.Entry<Integer, Integer> entry : reflection.scores().entrySet()) {
                    statement.setInt(1, month);
                    statement.setInt(2, entry.getValue());
                    statement.setInt(3, entry.getKey());
                    statement.setInt(4, userId);
                    statement.executeUpdate();
                }
            }
            connection.commit();
        }
    }
}
