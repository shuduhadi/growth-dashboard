package dev.shudu.growth;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;

public class ProfileRepository {

    private final DataSource dataSource;
    private final int userId;
    private final Vault.Words words;

    public ProfileRepository(DataSource dataSource, int userId, Vault.Words words) {
        this.dataSource = dataSource;
        this.userId = userId;
        this.words = words;
    }

    public Profile find() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT name, birthday, colours FROM profile WHERE user_id = ?")) {
            statement.setInt(1, userId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next()
                        ? new Profile(words.open(rows.getString("name")), words.open(rows.getString("birthday")), rows.getString("colours"))
                        : new Profile("", null, "ember");
            }
        }
    }

    // Saves the name and birthday. The colours have their own button.
    public void save(Profile profile) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO profile (user_id, name, birthday) VALUES (?, ?, ?)
                     ON CONFLICT (user_id) DO UPDATE
                     SET name = EXCLUDED.name, birthday = EXCLUDED.birthday
                     """)) {
            statement.setInt(1, userId);
            statement.setString(2, words.lock(profile.name()));
            statement.setString(3, words.lock(profile.birthday()));
            statement.executeUpdate();
        }
    }

    public void saveColours(String colours) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO profile (user_id, name, colours) VALUES (?, '', ?)
                     ON CONFLICT (user_id) DO UPDATE SET colours = EXCLUDED.colours
                     """)) {
            statement.setInt(1, userId);
            statement.setString(2, colours);
            statement.executeUpdate();
        }
    }
}
