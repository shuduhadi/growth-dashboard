package dev.shudu.growth;

import java.io.Console;

// The last resort, run on the laptop when both the password and the recovery code are lost
public class ResetPassword {

    public static void main(String[] args) throws Exception {
        Console console = System.console();
        if (console == null) {
            System.out.println("Run this in a normal terminal.");
            return;
        }

        String password = new String(console.readPassword("New password: "));
        String again = new String(console.readPassword("Same again: "));
        String problem = Passwords.problem(password);

        if (problem != null) {
            System.out.println(problem);
        } else if (!password.equals(again)) {
            System.out.println("Those don't match.");
        } else {
            String code = Passwords.newRecoveryCode();
            new LoginRepository(Database.connect()).save(new LoginRepository.Login(
                    Passwords.hash(password), Passwords.hash(Passwords.tidy(code))));
            System.out.println("Done. Your new recovery code, shown only once: " + code);
        }
    }
}
