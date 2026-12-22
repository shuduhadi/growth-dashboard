package dev.shudu.growth;

import io.javalin.http.Context;
import io.javalin.http.UnauthorizedResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import org.mindrot.jbcrypt.BCrypt;

public class Auth {

    private static final Set<String> PUBLIC_PATHS =
            Set.of("/health", "/login", "/login.html", "/style.css", "/quicksand.woff2");
    private static final int MAX_WRONG_GUESSES = 5;
    private static final Duration LOCK_TIME = Duration.ofMinutes(1);

    private final String passwordHash;
    private int wrongGuesses = 0;
    private Instant lockedUntil = Instant.MIN;

    public Auth(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    // Runs before every request. Anything not on the public list needs a login.
    public void guard(Context ctx) {
        if (PUBLIC_PATHS.contains(ctx.path()) || ctx.sessionAttribute("loggedIn") != null) {
            return;
        }
        if (ctx.path().equals("/") || ctx.path().endsWith(".html")) {
            ctx.redirect("/login.html");
            ctx.skipRemainingHandlers();
            return;
        }
        throw new UnauthorizedResponse("Please log in");
    }

    public void login(Context ctx) {
        String password = ctx.formParam("password");

        if (isLocked()) {
            ctx.redirect("/login.html?error=locked");
        } else if (password != null && passwordMatches(password)) {
            ctx.req().getSession(true);
            ctx.req().changeSessionId();
            ctx.sessionAttribute("loggedIn", true);
            ctx.redirect("/");
        } else {
            ctx.redirect("/login.html?error=wrong");
        }
    }

    public void logout(Context ctx) {
        ctx.req().getSession().invalidate();
        ctx.redirect("/login.html");
    }

    private synchronized boolean isLocked() {
        return Instant.now().isBefore(lockedUntil);
    }

    private synchronized boolean passwordMatches(String password) {
        if (BCrypt.checkpw(password, passwordHash)) {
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