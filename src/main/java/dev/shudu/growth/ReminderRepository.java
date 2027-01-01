package dev.shudu.growth;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import javax.sql.DataSource;

public class ReminderRepository {

    // topic is the secret name the ntfy app listens to. It is null when there is no reminder.
    public record Setting(String topic, String at) {}

    public record Due(int userId, String topic) {}

    private static final SecureRandom RANDOM = new SecureRandom();

    private final DataSource dataSource;
    private final int userId;

    public ReminderRepository(DataSource dataSource, int userId) {
        this.dataSource = dataSource;
        this.userId = userId;
    }

    public Setting find() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT topic, at FROM reminders WHERE user_id = ? AND wanted")) {
            statement.setInt(1, userId);
            try (ResultSet row = statement.executeQuery()) {
                return row.next()
                        ? new Setting(row.getString("topic"), row.getString("at").substring(0, 5))
                        : new Setting(null, null);
            }
        }
    }

    // Turns it on, or changes the time. The topic is made here, so nobody can aim reminders at someone else.
    public void save(LocalTime at) throws SQLException {
        byte[] bytes = new byte[12];
        RANDOM.nextBytes(bytes);
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO reminders (user_id, topic, at) VALUES (?, ?, ?)
                     ON CONFLICT (user_id) DO UPDATE SET at = EXCLUDED.at, wanted = TRUE
                     """)) {
            statement.setInt(1, userId);
            statement.setString(2, "bloom365-" + HexFormat.of().formatHex(bytes));
            statement.setObject(3, at);
            statement.executeUpdate();
        }
    }

    public void turnOff() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE reminders SET wanted = FALSE WHERE user_id = ?")) {
            statement.setInt(1, userId);
            statement.executeUpdate();
        }
    }

    // Takes over a reminder that was set up in .env. What was chosen in the app wins.
    static void addFromEnv(DataSource dataSource, String topic, LocalTime at) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO reminders (user_id, topic, at) VALUES (?, ?, ?) ON CONFLICT (user_id) DO NOTHING
                     """)) {
            statement.setInt(1, UserRepository.OWNER);
            statement.setString(2, topic);
            statement.setObject(3, at);
            statement.executeUpdate();
        }
    }

    // Everyone whose time came in the last hour, who has not checked in or been reminded today
    static List<Due> due(DataSource dataSource, LocalDateTime now) throws SQLException {
        String sql = """
                SELECT r.user_id, r.topic
                FROM reminders r
                WHERE r.wanted
                  AND r.sent_on IS DISTINCT FROM ?
                  AND ?::time - r.at BETWEEN INTERVAL '0' AND INTERVAL '1 hour'
                  AND NOT EXISTS (SELECT 1 FROM check_ins c WHERE c.user_id = r.user_id AND c.check_date = ?)
                """;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, now.toLocalDate());
            statement.setObject(2, now.toLocalTime());
            statement.setObject(3, now.toLocalDate());
            List<Due> due = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    due.add(new Due(rows.getInt("user_id"), rows.getString("topic")));
                }
            }
            return due;
        }
    }

    static void markSent(DataSource dataSource, int userId, LocalDate day) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE reminders SET sent_on = ? WHERE user_id = ?")) {
            statement.setObject(1, day);
            statement.setInt(2, userId);
            statement.executeUpdate();
        }
    }
}
