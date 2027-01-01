package dev.shudu.growth;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.stream.Collectors;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.sql.DataSource;

// Encrypts what people type before it reaches the database, and opens it again for its owner.
// Someone looking at the database or a copy of it sees only scrambled text. The key is in .env,
// so whoever runs the server could still open it if they set out to.
public class Vault {

    private static final String MARK = "v1:"; // how locked text starts
    private static final int NONCE = 12; // bytes
    private static final int TAG = 128; // bits
    private static final SecureRandom RANDOM = new SecureRandom();

    // Every column people type into, and whose each row is. A new one only needs a line here
    // and words.lock / words.open in its repository.
    private record Typed(String table, String person, String... columns) {}

    private static final String BY_YEAR = "(SELECT user_id FROM years y WHERE y.id = t.year_id)";
    private static final String BY_PILLAR =
            "(SELECT y.user_id FROM pillars p JOIN years y ON y.id = p.year_id WHERE p.id = t.pillar_id)";
    private static final List<Typed> TYPED = List.of(
            new Typed("years", "t.user_id", "title", "principle", "vision", "mission", "letter"),
            new Typed("quarters", BY_YEAR, "theme", "focus"),
            new Typed("areas", "t.user_id", "name"),
            new Typed("pillars", BY_YEAR, "name", "label"),
            new Typed("goals", BY_PILLAR, "title"),
            new Typed("check_ins", "t.user_id", "note"),
            new Typed("reflections", BY_YEAR, "proud", "challenged", "learned", "focus"),
            new Typed("entries", BY_YEAR, "data"),
            new Typed("profile", "t.user_id", "name", "birthday"));

    private final SecretKey key;

    // The key is 32 random bytes, written as base64
    Vault(String base64Key) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(base64Key.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("DATA_KEY must be base64", e);
        }
        if (bytes.length != 32) {
            throw new IllegalStateException("DATA_KEY must be 32 bytes");
        }
        key = new SecretKeySpec(bytes, "AES");
    }

    // Locks and opens the words of one person. Text locked for one person can't be opened for another.
    class Words {

        private final byte[] person;

        private Words(int userId) {
            person = ("person " + userId).getBytes(StandardCharsets.UTF_8);
        }

        String lock(String text) {
            if (text == null) {
                return null;
            }
            byte[] nonce = new byte[NONCE];
            RANDOM.nextBytes(nonce);
            byte[] locked = run(Cipher.ENCRYPT_MODE, nonce, text.getBytes(StandardCharsets.UTF_8));
            byte[] both = Arrays.copyOf(nonce, NONCE + locked.length);
            System.arraycopy(locked, 0, both, NONCE, locked.length);
            return MARK + Base64.getEncoder().encodeToString(both);
        }

        // Text saved before there was a key is returned as it is
        String open(String text) {
            if (text == null || !text.startsWith(MARK)) {
                return text;
            }
            byte[] both = Base64.getDecoder().decode(text.substring(MARK.length()));
            byte[] opened = run(Cipher.DECRYPT_MODE, Arrays.copyOf(both, NONCE),
                    Arrays.copyOfRange(both, NONCE, both.length));
            return new String(opened, StandardCharsets.UTF_8);
        }

        private byte[] run(int mode, byte[] nonce, byte[] input) {
            try {
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(mode, key, new GCMParameterSpec(TAG, nonce));
                cipher.updateAAD(person);
                return cipher.doFinal(input);
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException("Could not lock or open text", e);
            }
        }
    }

    Words of(int userId) {
        return new Words(userId);
    }

    // Run before the app starts: makes sure this is the right key, then locks anything still readable
    void prepare(DataSource dataSource) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            checkKey(connection);
            List<String> changed = new ArrayList<>();
            connection.setAutoCommit(false);
            for (Typed typed : TYPED) {
                if (lockOld(connection, typed)) {
                    changed.add(typed.table());
                }
            }
            connection.commit();
            connection.setAutoCommit(true);
            // Changed rows leave their old version in the file until it is rewritten
            for (String table : changed) {
                try (Statement statement = connection.createStatement()) {
                    statement.execute("VACUUM FULL " + table);
                }
            }
        }
    }

    private void checkKey(Connection connection) throws SQLException {
        Words words = of(0);
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO key_check (id, word) VALUES (1, ?) ON CONFLICT (id) DO NOTHING")) {
            statement.setString(1, words.lock("bloom"));
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement("SELECT word FROM key_check");
             ResultSet row = statement.executeQuery()) {
            row.next();
            words.open(row.getString("word"));
        } catch (IllegalStateException e) {
            throw new IllegalStateException(
                    "DATA_KEY is not the key this database was locked with. Put the old one back in .env.", e);
        }
    }

    private boolean lockOld(Connection connection, Typed typed) throws SQLException {
        List<String> columns = List.of(typed.columns());
        String select = "SELECT t.ctid::text AS place, " + typed.person() + " AS person, " + String.join(", ", columns)
                + " FROM " + typed.table() + " t WHERE "
                + columns.stream().map(c -> c + " NOT LIKE '" + MARK + "%'").collect(Collectors.joining(" OR "));
        String update = "UPDATE " + typed.table() + " SET "
                + columns.stream().map(c -> c + " = ?").collect(Collectors.joining(", ")) + " WHERE ctid = ?::tid";

        boolean any = false;
        try (PreparedStatement read = connection.prepareStatement(select);
             PreparedStatement write = connection.prepareStatement(update);
             ResultSet rows = read.executeQuery()) {
            while (rows.next()) {
                Words words = of(rows.getInt("person"));
                for (int i = 0; i < columns.size(); i++) {
                    write.setString(i + 1, words.lock(words.open(rows.getString(columns.get(i)))));
                }
                write.setString(columns.size() + 1, rows.getString("place"));
                write.executeUpdate();
                any = true;
            }
        }
        return any;
    }
}
