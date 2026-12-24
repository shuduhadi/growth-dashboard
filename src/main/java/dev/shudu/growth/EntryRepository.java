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

    private static final ObjectMapper JSON = new ObjectMapper();

    private final DataSource dataSource;

    public EntryRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public List<Entry> find(int year, String kind) throws SQLException {
        String sql = """
                SELECT e.id, e.data
                FROM entries e
                JOIN years y ON y.id = e.year_id
                WHERE y.year = ? AND e.kind = ?
                ORDER BY e.position, e.id
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, year);
            statement.setString(2, kind);
            List<Entry> entries = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    entries.add(new Entry(rows.getInt("id"), parse(rows.getString("data"))));
                }
            }
            return entries;
        }
    }

    // Adds to the end of the list. Empty if the year has no plan.
    public Optional<Integer> add(int year, String kind, Map<String, Object> data) throws SQLException {
        String sql = """
                INSERT INTO entries (year_id, kind, data, position)
                SELECT y.id, ?, ?::jsonb,
                       COALESCE((SELECT max(position) FROM entries WHERE year_id = y.id AND kind = ?), 0) + 1
                FROM years y
                WHERE y.year = ?
                RETURNING id
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, kind);
            statement.setString(2, write(data));
            statement.setString(3, kind);
            statement.setInt(4, year);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? Optional.of(row.getInt("id")) : Optional.empty();
            }
        }
    }

    public Optional<String> kindOf(int id) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT kind FROM entries WHERE id = ?")) {

            statement.setInt(1, id);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? Optional.of(row.getString("kind")) : Optional.empty();
            }
        }
    }

    public void update(int id, Map<String, Object> data) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE entries SET data = ?::jsonb WHERE id = ?")) {

            statement.setString(1, write(data));
            statement.setInt(2, id);
            statement.executeUpdate();
        }
    }

    public void remove(int id) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM entries WHERE id = ?")) {

            statement.setInt(1, id);
            statement.executeUpdate();
        }
    }

    public void reorder(int year, List<Integer> ids) throws SQLException {
        String sql = """
                UPDATE entries SET position = ?
                WHERE id = ? AND year_id = (SELECT id FROM years WHERE year = ?)
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            for (int i = 0; i < ids.size(); i++) {
                statement.setInt(1, i + 1);
                statement.setInt(2, ids.get(i));
                statement.setInt(3, year);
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

    private static String write(Map<String, Object> data) {
        try {
            return JSON.writeValueAsString(data);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not write JSON", e);
        }
    }
}
