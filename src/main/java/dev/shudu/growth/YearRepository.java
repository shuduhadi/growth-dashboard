package dev.shudu.growth;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import javax.sql.DataSource;

public class YearRepository {

    private final DataSource dataSource;

    public YearRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public Optional<Year> find(int year) throws SQLException {
        String sql = "SELECT year, title, principle FROM years WHERE year = ?";

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, year);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) {
                    return Optional.empty();
                }
                return Optional.of(new Year(row.getInt("year"), row.getString("title"), row.getString("principle")));
            }
        }
    }

    // Starts the next year with the same title, principle and pillars.
    // Returns false if the next year already has a plan.
    public boolean copyToNextYear(int year) throws SQLException {
        String addYear = """
                INSERT INTO years (year, title, principle)
                SELECT year + 1, replace(title, year::text, (year + 1)::text), principle
                FROM years
                WHERE year = ?
                ON CONFLICT (year) DO NOTHING
                """;
        String addPillars = """
                INSERT INTO pillars (year_id, area_id, name, position)
                SELECT next.id, p.area_id, p.name, p.position
                FROM pillars p
                JOIN years old ON old.id = p.year_id
                JOIN years next ON next.year = old.year + 1
                WHERE old.year = ?
                """;

        // Both happen, or neither does. Closing without a commit rolls back.
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(addYear)) {
                statement.setInt(1, year);
                if (statement.executeUpdate() == 0) {
                    connection.rollback();
                    return false;
                }
            }
            try (PreparedStatement statement = connection.prepareStatement(addPillars)) {
                statement.setInt(1, year);
                statement.executeUpdate();
            }
            connection.commit();
            return true;
        }
    }
}
