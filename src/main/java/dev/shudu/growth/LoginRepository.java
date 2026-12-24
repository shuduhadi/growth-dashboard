package dev.shudu.growth;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import javax.sql.DataSource;

public class LoginRepository {

    // recoveryHash is null when there is no recovery code
    public record Login(String passwordHash, String recoveryHash) {}

    private final DataSource dataSource;

    public LoginRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public Optional<Login> find() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT password_hash, recovery_hash FROM login WHERE id = 1");
             ResultSet rows = statement.executeQuery()) {
            return rows.next()
                    ? Optional.of(new Login(rows.getString("password_hash"), rows.getString("recovery_hash")))
                    : Optional.empty();
        }
    }

    public void save(Login login) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO login (id, password_hash, recovery_hash) VALUES (1, ?, ?)
                     ON CONFLICT (id) DO UPDATE
                     SET password_hash = EXCLUDED.password_hash, recovery_hash = EXCLUDED.recovery_hash
                     """)) {
            statement.setString(1, login.passwordHash());
            statement.setString(2, login.recoveryHash());
            statement.executeUpdate();
        }
    }
}
