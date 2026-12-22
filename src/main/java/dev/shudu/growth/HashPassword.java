package dev.shudu.growth;

import java.io.Console;
import org.mindrot.jbcrypt.BCrypt;

// Run once to turn your password into a hash for .env
public class HashPassword {

    public static void main(String[] args) {
        Console console = System.console();
        if (console == null) {
            System.out.println("Run this in a normal terminal.");
            return;
        }

        String password = new String(console.readPassword("New password: "));
        String again = new String(console.readPassword("Same again: "));

        if (password.length() < 12) {
            System.out.println("Use at least 12 characters.");
        } else if (!password.equals(again)) {
            System.out.println("Those don't match.");
        } else {
            System.out.println("APP_PASSWORD_HASH='" + BCrypt.hashpw(password, BCrypt.gensalt(12)) + "'");
        }
    }
}