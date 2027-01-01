package dev.shudu.growth;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

public class CheckInRepository {

    private final DataSource dataSource;

    public CheckInRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    // Saves a day, or updates it if it's already there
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

    // One day, if it exists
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

    // Every check-in between two dates, for the calendar and notes
    public List<DayCheckIn> findBetween(LocalDate from, LocalDate to) throws SQLException {
        String sql = """
                SELECT check_date, devotional, minutes, note
                FROM check_ins
                WHERE check_date BETWEEN ? AND ?
                ORDER BY check_date
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setObject(1, from);
            statement.setObject(2, to);

            List<DayCheckIn> days = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    days.add(new DayCheckIn(
                            rows.getObject("check_date", LocalDate.class).toString(),
                            rows.getBoolean("devotional"),
                            rows.getInt("minutes"),
                            rows.getString("note")));
                }
            }
            return days;
        }
    }

    public Streak streak(LocalDate today) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT check_date FROM check_ins WHERE check_date <= ? ORDER BY check_date")) {

            statement.setObject(1, today);

            List<LocalDate> dates = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    dates.add(rows.getObject("check_date", LocalDate.class));
                }
            }
            return Streak.of(dates, today);
        }
    }

    // Total minutes for each area between two dates, for the chart
    public List<AreaTime> timePerArea(LocalDate from, LocalDate to) throws SQLException {
        // Areas are added up across years, and shown under the name they have in the year of "to"
        String sql = """
                SELECT COALESCE(cur.label, a.name) AS area, COALESCE(SUM(c.minutes), 0) AS minutes
                FROM areas a
                LEFT JOIN (SELECT p2.area_id, p2.label, p2.position, p2.removed
                           FROM pillars p2 JOIN years y ON y.id = p2.year_id
                           WHERE y.year = ?) cur ON cur.area_id = a.id
                LEFT JOIN pillars p ON p.area_id = a.id
                LEFT JOIN check_ins c ON c.pillar_id = p.id
                                     AND c.check_date BETWEEN ? AND ?
                GROUP BY a.id, a.name, cur.area_id, cur.label, cur.position, cur.removed
                HAVING (cur.area_id IS NOT NULL AND NOT cur.removed) OR COALESCE(SUM(c.minutes), 0) > 0
                ORDER BY cur.position, a.id
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, to.getYear());
            statement.setObject(2, from);
            statement.setObject(3, to);

            List<AreaTime> times = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    times.add(new AreaTime(rows.getString("area"), rows.getInt("minutes")));
                }
            }
            return times;
        }
    }
}