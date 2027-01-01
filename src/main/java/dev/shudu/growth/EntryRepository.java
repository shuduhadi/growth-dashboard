package dev.shudu.growth;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;

public class EntryRepository {

    // An entry belongs to a year, and the year belongs to a person
    private static final String MINE = " AND year_id IN (SELECT id FROM years WHERE user_id = ?)";

    private static final ObjectMapper JSON = new ObjectMapper();

    private final DataSource dataSource;
    private final int userId;
    private final Vault.Words words;

    public EntryRepository(DataSource dataSource, int userId, Vault.Words words) {
        this.dataSource = dataSource;
        this.userId = userId;
        this.words = words;
    }

    public List<Entry> find(int year, String kind) throws SQLException {
        String sql = """
                SELECT e.id, e.data
                FROM entries e
                JOIN years y ON y.id = e.year_id
                WHERE y.year = ? AND e.kind = ? AND y.user_id = ?
                ORDER BY e.position, e.id
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, year);
            statement.setString(2, kind);
            statement.setInt(3, userId);
            List<Entry> entries = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    entries.add(new Entry(rows.getInt("id"), parse(words.open(rows.getString("data")))));
                }
            }
            return entries;
        }
    }

    // Adds to the end of the list. Empty if the year has no plan.
    public Optional<Integer> add(int year, String kind, Map<String, Object> data) throws SQLException {
        String sql = """
                INSERT INTO entries (year_id, kind, data, position)
                SELECT y.id, ?, ?,
                       COALESCE((SELECT max(position) FROM entries WHERE year_id = y.id AND kind = ?), 0) + 1
                FROM years y
                WHERE y.year = ? AND y.user_id = ?
                RETURNING id
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, kind);
            statement.setString(2, words.lock(write(data)));
            statement.setString(3, kind);
            statement.setInt(4, year);
            statement.setInt(5, userId);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? Optional.of(row.getInt("id")) : Optional.empty();
            }
        }
    }

    public Optional<String> kindOf(int id) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT kind FROM entries WHERE id = ?" + MINE)) {

            statement.setInt(1, id);
            statement.setInt(2, userId);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? Optional.of(row.getString("kind")) : Optional.empty();
            }
        }
    }

    public void update(int id, Map<String, Object> data) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE entries SET data = ? WHERE id = ?" + MINE)) {

            statement.setString(1, words.lock(write(data)));
            statement.setInt(2, id);
            statement.setInt(3, userId);
            statement.executeUpdate();
        }
    }

    public void remove(int id) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM entries WHERE id = ?" + MINE)) {

            statement.setInt(1, id);
            statement.setInt(2, userId);
            statement.executeUpdate();
        }
    }

    public void reorder(int year, List<Integer> ids) throws SQLException {
        String sql = """
                UPDATE entries SET position = ?
                WHERE id = ? AND year_id = (SELECT id FROM years WHERE year = ? AND user_id = ?)
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            for (int i = 0; i < ids.size(); i++) {
                statement.setInt(1, i + 1);
                statement.setInt(2, ids.get(i));
                statement.setInt(3, year);
                statement.setInt(4, userId);
                statement.executeUpdate();
            }
        }
    }

    private static Map<String, Object> parse(String json) {
        try {
            return JSON.readValue(json, new TypeReference<>() { });
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored data is not JSON", e);
        }
    }

    static String write(Map<String, Object> data) {
        try {
            return JSON.writeValueAsString(data);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not write JSON", e);
        }
    }
}
