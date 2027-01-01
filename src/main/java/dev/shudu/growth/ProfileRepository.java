package dev.shudu.growth;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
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
                     "SELECT name, birthday, colours, faith FROM profile WHERE user_id = ?")) {
            statement.setInt(1, userId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next()
                        ? new Profile(words.open(rows.getString("name")), words.open(rows.getString("birthday")),
                                rows.getString("colours"), rows.getBoolean("faith"))
                        : new Profile("", null, "ember", true);
            }
        }
    }

    // Saves the name, birthday and faith choice. The colours have their own button.
    public void save(Profile profile) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO profile (user_id, name, birthday, faith) VALUES (?, ?, ?, COALESCE(?, TRUE))
                     ON CONFLICT (user_id) DO UPDATE
                     SET name = EXCLUDED.name, birthday = EXCLUDED.birthday, faith = COALESCE(?, profile.faith)
                     """)) {
            statement.setInt(1, userId);
            statement.setString(2, words.lock(profile.name()));
            statement.setString(3, words.lock(profile.birthday()));
            statement.setObject(4, profile.faith(), Types.BOOLEAN);
            statement.setObject(5, profile.faith(), Types.BOOLEAN);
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
