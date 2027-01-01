package dev.shudu.growth;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;

public class ProfileRepository {

    private final DataSource dataSource;

    public ProfileRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public Profile find() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT name, birthday FROM profile WHERE id = 1");
             ResultSet rows = statement.executeQuery()) {
            return rows.next()
                    ? new Profile(rows.getString("name"), rows.getString("birthday"))
                    : new Profile("", null);
        }
    }

    public void save(Profile profile) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO profile (id, name, birthday) VALUES (1, ?, ?)
                     ON CONFLICT (id) DO UPDATE
                     SET name = EXCLUDED.name, birthday = EXCLUDED.birthday
                     """)) {
            statement.setString(1, profile.name());
            statement.setDate(2, profile.birthday() == null ? null : Date.valueOf(profile.birthday()));
            statement.executeUpdate();
        }
    }
}
