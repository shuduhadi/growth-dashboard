package dev.shudu.growth;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

public class PillarRepository {

    private final DataSource dataSource;

    public PillarRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public boolean exists(int id) throws SQLException {
        String sql = "SELECT 1 FROM pillars WHERE id = ?";

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, id);
            try (ResultSet row = statement.executeQuery()) {
                return row.next();
            }
        }
    }

    public List<Pillar> findByYear(int year) throws SQLException {
        String sql = """
                SELECT p.id, a.name AS area, p.name, p.position
                FROM pillars p
                JOIN areas a ON a.id = p.area_id
                JOIN years y ON y.id = p.year_id
                WHERE y.year = ?
                ORDER BY p.position
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, year);

            List<Pillar> pillars = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    pillars.add(new Pillar(
                            rows.getInt("id"),
                            rows.getString("area"),
                            rows.getString("name"),
                            rows.getInt("position")));
                }
            }
            return pillars;
        }
    }
}