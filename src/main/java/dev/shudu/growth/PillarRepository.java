package dev.shudu.growth;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

public class PillarRepository {

    private final DataSource dataSource;
    private final int userId;
    private final Vault.Words words;

    public PillarRepository(DataSource dataSource, int userId, Vault.Words words) {
        this.dataSource = dataSource;
        this.userId = userId;
        this.words = words;
    }

    public boolean exists(int id) throws SQLException {
        String sql = "SELECT 1 FROM pillars p JOIN years y ON y.id = p.year_id WHERE p.id = ? AND y.user_id = ?";

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, id);
            statement.setInt(2, userId);
            try (ResultSet row = statement.executeQuery()) {
                return row.next();
            }
        }
    }

    // Adds an area to a year. Returns false if the year already has one with that name.
    public boolean add(int year, String name) throws SQLException {
        if (nameTaken(year, name, 0)) {
            return false;
        }
        String sql = """
                INSERT INTO pillars (year_id, area_id, name, position, label)
                SELECT y.id, ?, ?, COALESCE((SELECT max(position) FROM pillars WHERE year_id = y.id), 0) + 1, ?
                FROM years y
                WHERE y.year = ? AND y.user_id = ?
                ON CONFLICT (year_id, area_id) DO UPDATE SET removed = FALSE, label = EXCLUDED.label
                """;

        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            int area = areaNamed(connection, name);
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setInt(1, area);
                statement.setString(2, words.lock(name));
                statement.setString(3, words.lock(name));
                statement.setInt(4, year);
                statement.setInt(5, userId);
                statement.executeUpdate();
            }
            connection.commit();
            return true;
        }
    }

    // The area with this name from any year, or a new one. The names are locked, so they are compared here.
    private int areaNamed(Connection connection, String name) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id, name FROM areas WHERE user_id = ? ORDER BY id")) {
            statement.setInt(1, userId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    if (words.open(rows.getString("name")).equalsIgnoreCase(name)) {
                        return rows.getInt("id");
                    }
                }
            }
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO areas (user_id, name) VALUES (?, ?) RETURNING id")) {
            statement.setInt(1, userId);
            statement.setString(2, words.lock(name));
            try (ResultSet row = statement.executeQuery()) {
                row.next();
                return row.getInt("id");
            }
        }
    }

    // The year a pillar belongs to
    public Optional<Integer> yearOf(int id) throws SQLException {
        String sql = "SELECT y.year FROM pillars p JOIN years y ON y.id = p.year_id WHERE p.id = ? AND y.user_id = ?";

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, id);
            statement.setInt(2, userId);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? Optional.of(row.getInt("year")) : Optional.empty();
            }
        }
    }

    public boolean nameTaken(int year, String name, int exceptId) throws SQLException {
        return findByYear(year).stream().anyMatch(p -> p.id() != exceptId && p.area().equalsIgnoreCase(name));
    }

    // Renames an area for its own year only
    public void rename(int id, String name) throws SQLException {
        String sql = "UPDATE pillars SET label = ? WHERE id = ? AND year_id IN (SELECT id FROM years WHERE user_id = ?)";

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, words.lock(name));
            statement.setInt(2, id);
            statement.setInt(3, userId);
            statement.executeUpdate();
        }
    }

    public void remove(int id) throws SQLException {
        String sql = "UPDATE pillars SET removed = TRUE WHERE id = ? AND year_id IN (SELECT id FROM years WHERE user_id = ?)";

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, id);
            statement.setInt(2, userId);
            statement.executeUpdate();
        }
    }

    public void reorder(int year, List<Integer> ids) throws SQLException {
        String sql = """
                UPDATE pillars SET position = ?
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

    public List<Pillar> findByYear(int year) throws SQLException {
        String sql = """
                SELECT p.id, COALESCE(p.label, a.name) AS area, p.name, p.position
                FROM pillars p
                JOIN areas a ON a.id = p.area_id
                JOIN years y ON y.id = p.year_id
                WHERE y.year = ? AND y.user_id = ? AND NOT p.removed
                ORDER BY p.position, p.id
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, year);
            statement.setInt(2, userId);

            List<Pillar> pillars = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    pillars.add(new Pillar(
                            rows.getInt("id"),
                            words.open(rows.getString("area")),
                            words.open(rows.getString("name")),
                            rows.getInt("position")));
                }
            }
            return pillars;
        }
    }
}