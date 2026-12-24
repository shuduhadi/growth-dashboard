package dev.shudu.growth;

import io.javalin.http.Context;
import io.javalin.http.UnauthorizedResponse;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import org.mindrot.jbcrypt.BCrypt;

public class Auth {

    private static final Set<String> PUBLIC_PATHS =
            Set.of("/health", "/login", "/login.html",
                    "/recover", "/forgot.html", "/password.js", "/style.css", "/quicksand.woff2");
    private static final int MAX_WRONG_GUESSES = 5;
    private static final Duration LOCK_TIME = Duration.ofMinutes(1);

    private final LoginRepository logins;
    private final String startingHash; // from .env, used until the password is changed in the app
    private int wrongGuesses = 0;
    private Instant lockedUntil = Instant.MIN;

    public Auth(LoginRepository logins, String startingHash) {
        this.logins = logins;
        this.startingHash = startingHash;
    }

    // Runs before every request. Anything not on the public list needs a login.
    public void guard(Context ctx) throws SQLException {
        if (PUBLIC_PATHS.contains(ctx.path())) {
            return;
        }
        // A login stops counting once the password changes, on every device
        String loggedInWith = ctx.sessionAttribute("loggedIn");
        if (loggedInWith != null && loggedInWith.equals(current().passwordHash())) {
            return;
        }
        if (ctx.path().equals("/") || ctx.path().endsWith(".html")) {
            ctx.redirect("/login.html");
            ctx.skipRemainingHandlers();
            return;
        }
        throw new UnauthorizedResponse("Please log in");
    }

    public void login(Context ctx) throws SQLException {
        String password = ctx.formParam("password");
        String hash = current().passwordHash();

        if (isLocked()) {
            ctx.redirect("/login.html?error=locked");
        } else if (password != null && matches(password, hash)) {
            remember(ctx, hash);
            ctx.redirect("/");
        } else {
            ctx.redirect("/login.html?error=wrong");
        }
    }

    public void logout(Context ctx) {
        ctx.req().getSession().invalidate();
        ctx.redirect("/login.html");
    }

    // Needs a login and the current password. Answers with a new recovery code.
    public void changePassword(Context ctx) throws SQLException {
        String current = ctx.formParam("current");
        String password = ctx.formParam("password");

        if (isLocked()) {
            fail(ctx, 429, "Too many tries. Wait a minute, then try again.");
        } else if (current == null || !matches(current, current().passwordHash())) {
            fail(ctx, 400, "Your current password isn’t right.");
        } else if (Passwords.problem(password) != null) {
            fail(ctx, 400, Passwords.problem(password));
        } else {
            replace(ctx, password);
        }
    }

    // Public. The recovery code stands in for the forgotten password, and works once.
    public void recover(Context ctx) throws SQLException {
        String code = Passwords.tidy(ctx.formParam("code"));
        String password = ctx.formParam("password");

        if (isLocked()) {
            fail(ctx, 429, "Too many tries. Wait a minute, then try again.");
        } else if (Passwords.problem(password) != null) {
            fail(ctx, 400, Passwords.problem(password));
        } else if (!useCode(code, password, ctx)) {
            fail(ctx, 400, "That code isn’t right.");
        }
    }

    // One at a time, so the same code can't be used twice
    private synchronized boolean useCode(String code, String password, Context ctx) throws SQLException {
        String hash = current().recoveryHash();
        if (hash == null || !matches(code, hash)) {
            return false;
        }
        replace(ctx, password);
        return true;
    }

    private void replace(Context ctx, String password) throws SQLException {
        String code = Passwords.newRecoveryCode();
        String hash = Passwords.hash(password);
        logins.save(new LoginRepository.Login(hash, Passwords.hash(Passwords.tidy(code))));
        remember(ctx, hash);
        ctx.json(Map.of("recoveryCode", code));
    }

    private LoginRepository.Login current() throws SQLException {
        return logins.find().orElseGet(() -> new LoginRepository.Login(startingHash, null));
    }

    private static void remember(Context ctx, String hash) {
        ctx.req().getSession(true);
        ctx.req().changeSessionId();
        ctx.sessionAttribute("loggedIn", hash);
    }

    private static void fail(Context ctx, int status, String message) {
        ctx.status(status).json(Map.of("message", message));
    }

    private synchronized boolean isLocked() {
        return Instant.now().isBefore(lockedUntil);
    }

    // Shared by logging in, changing and recovering, so guesses add up
    private synchronized boolean matches(String guess, String hash) {
        if (BCrypt.checkpw(guess, hash)) {
            wrongGuesses = 0;
            return true;
        }
        wrongGuesses++;
        if (wrongGuesses >= MAX_WRONG_GUESSES) {
            lockedUntil = Instant.now().plus(LOCK_TIME);
            wrongGuesses = 0;
        }
        return false;
    }
}
