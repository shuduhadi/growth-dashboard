package dev.shudu.growth;

import java.security.SecureRandom;
import java.util.Locale;
import org.mindrot.jbcrypt.BCrypt;

public class Passwords {

    static final int SHORTEST = 12;
    // No 0/O or 1/I, so a code copied onto paper can be typed back
    private static final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    static String hash(String text) {
        return BCrypt.hashpw(text, BCrypt.gensalt(12));
    }

    // What is wrong with a new password, or null if it is fine
    static String problem(String password) {
        if (password == null || password.length() < SHORTEST) {
            return "Use at least " + SHORTEST + " characters.";
        }
        // bcrypt ignores everything after 72 bytes
        if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            return "Use 72 characters or fewer.";
        }
        return null;
    }

    static String newRecoveryCode() {
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            if (i > 0 && i % 4 == 0) {
                code.append('-');
            }
            code.append(LETTERS.charAt(RANDOM.nextInt(LETTERS.length())));
        }
        return code.toString();
    }

    // Spaces, dashes and small letters don't matter when typing a code back
    static String tidy(String code) {
        return code == null ? "" : code.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }
}
