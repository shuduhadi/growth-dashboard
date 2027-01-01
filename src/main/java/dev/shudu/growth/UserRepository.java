package dev.shudu.growth;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

// Who has an account, and the link that lets new people in
public class UserRepository {

    static final int OWNER = 1; // the person who runs the app
    static final int MOST_PEOPLE = 50; // the server is small, and a link can be passed on

    public record Person(int id, String email, String joinedOn) {}

    private static final SecureRandom RANDOM = new SecureRandom();

    private final DataSource dataSource;

    public UserRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public Optional<Person> find(int id) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id, email, joined_on FROM users WHERE id = ?")) {
            statement.setInt(1, id);
            return read(statement).stream().findFirst();
        }
    }

    public Optional<Person> findByGoogle(String googleId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id, email, joined_on FROM users WHERE google_id = ?")) {
            statement.setString(1, googleId);
            return read(statement).stream().findFirst();
        }
    }

    // Everyone who was invited
    public List<Person> invited() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id, email, joined_on FROM users WHERE id <> ? ORDER BY id")) {
            statement.setInt(1, OWNER);
            return read(statement);
        }
    }

    private static List<Person> read(PreparedStatement statement) throws SQLException {
        List<Person> people = new ArrayList<>();
        try (ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                people.add(new Person(rows.getInt("id"), rows.getString("email"), rows.getString("joined_on")));
            }
        }
        return people;
    }

    // Makes an account if the invite link is the current one and there is room
    public Optional<Person> join(String googleId, String email, String code) throws SQLException {
        if (code == null) {
            return Optional.empty();
        }
        String sql = """
                INSERT INTO users (google_id, email)
                SELECT ?, ? FROM invite
                WHERE code = ? AND (SELECT count(*) FROM users WHERE id <> ?) < ?
                ON CONFLICT (google_id) DO NOTHING
                """;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, googleId);
            statement.setString(2, email);
            statement.setString(3, code);
            statement.setInt(4, OWNER);
            statement.setInt(5, MOST_PEOPLE);
            statement.executeUpdate();
        }
        return findByGoogle(googleId);
    }

    public Optional<String> invite() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT code FROM invite");
             ResultSet row = statement.executeQuery()) {
            return row.next() ? Optional.of(row.getString("code")) : Optional.empty();
        }
    }

    // Makes a new link. Any older one stops working.
    public String newInvite() throws SQLException {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        String code = HexFormat.of().formatHex(bytes); // no dashes, which chat apps cut off links
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO invite (id, code) VALUES (1, ?)
                     ON CONFLICT (id) DO UPDATE SET code = EXCLUDED.code
                     """)) {
            statement.setString(1, code);
            statement.executeUpdate();
        }
        return code;
    }

    public void closeInvite() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM invite")) {
            statement.executeUpdate();
        }
    }

    // Deletes a person and everything they saved. This can't be undone.
    public void delete(int id) throws SQLException {
        if (id == OWNER) {
            throw new IllegalArgumentException("The person who runs the app can't be deleted");
        }
        String theirYears = "(SELECT id FROM years WHERE user_id = ?)";
        String theirPillars = "(SELECT id FROM pillars WHERE year_id IN " + theirYears + ")";
        // In this order because each table points at the ones after it. A table missing from
        // the list makes the whole thing fail, so nothing can be left behind unnoticed.
        List<String> deletes = List.of(
                "DELETE FROM scores WHERE pillar_id IN " + theirPillars,
                "DELETE FROM goals WHERE pillar_id IN " + theirPillars,
                "DELETE FROM check_ins WHERE user_id = ?",
                "DELETE FROM pillars WHERE year_id IN " + theirYears,
                "DELETE FROM reflections WHERE year_id IN " + theirYears,
                "DELETE FROM quarters WHERE year_id IN " + theirYears,
                "DELETE FROM entries WHERE year_id IN " + theirYears,
                "DELETE FROM years WHERE user_id = ?",
                "DELETE FROM areas WHERE user_id = ?",
                "DELETE FROM profile WHERE user_id = ?",
                "DELETE FROM reminders WHERE user_id = ?",
                "DELETE FROM users WHERE id = ?");

        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            for (String sql : deletes) {
                try (PreparedStatement statement = connection.prepareStatement(sql)) {
                    statement.setInt(1, id);
                    statement.executeUpdate();
                }
            }
            connection.commit();
        }
    }
}
