package dev.shudu.growth;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Optional;
import javax.sql.DataSource;

public class CheckInRepository {

    private final DataSource dataSource;

    public CheckInRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public void save(LocalDate date, CheckIn checkIn) throws SQLException {
        String sql = """
                INSERT INTO check_ins (check_date, devotional, pillar_id, minutes, note)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (check_date) DO UPDATE SET
                    devotional = EXCLUDED.devotional,
                    pillar_id  = EXCLUDED.pillar_id,
                    minutes    = EXCLUDED.minutes,
                    note       = EXCLUDED.note
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setObject(1, date);
            statement.setBoolean(2, checkIn.devotional());
            statement.setObject(3, checkIn.pillarId());
            statement.setInt(4, checkIn.minutes());
            statement.setString(5, checkIn.note());
            statement.executeUpdate();
        }
    }

    public Optional<CheckIn> findByDate(LocalDate date) throws SQLException {
        String sql = """
                SELECT devotional, pillar_id, minutes, note
                FROM check_ins
                WHERE check_date = ?
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setObject(1, date);

            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) {
                    return Optional.empty();
                }
                return Optional.of(new CheckIn(
                        row.getBoolean("devotional"),
                        row.getObject("pillar_id", Integer.class),
                        row.getInt("minutes"),
                        row.getString("note")));
            }
        }
    }
}