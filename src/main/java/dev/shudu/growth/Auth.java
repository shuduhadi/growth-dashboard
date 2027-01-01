package dev.shudu.growth;

import io.javalin.http.Context;
import io.javalin.http.UnauthorizedResponse;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.sql.DataSource;
import org.mindrot.jbcrypt.BCrypt;

public class Auth {

    private static final Set<String> PUBLIC_PATHS =
            Set.of("/health", "/login", "/login.html",
                    "/recover", "/forgot.html",
                    "/google/status", "/google/login", "/google/callback", "/join.html", "/privacy.html", "/password.js", "/style.css", "/colours.css", "/quicksand.woff2",
                    "/icon.svg", "/icon-180.png", "/icon-512.png", "/logo-dots.svg", "/logo-centre.svg", "/app.webmanifest");
    private static final int MAX_WRONG_GUESSES = 5;
    private static final Duration LOCK_TIME = Duration.ofMinutes(1);
    // How long after signing in with Google the old password isn't asked for
    private static final Duration FRESH = Duration.ofMinutes(10);
    private static final int THIRTY_DAYS = 30 * 24 * 60 * 60; // in seconds

    private final DataSource dataSource;
    private final Vault vault;
    private final LoginRepository logins; // only the person who runs the app has a password
    private final UserRepository users;
    private final String startingHash; // from .env, used until the password is changed in the app
    // Wrong guesses are counted per visitor, so a stranger can't lock the owner out
    private record Guesses(int wrong, Instant lockedUntil) {}

    private final Map<String, Guesses> guesses = new HashMap<>();

    public Auth(DataSource dataSource, Vault vault, String startingHash) {
        this.vault = vault;
        this.dataSource = dataSource;
        this.logins = new LoginRepository(dataSource);
        this.users = new UserRepository(dataSource);
        this.startingHash = startingHash;
    }

    // Runs before every request. Anything not on the public list needs a login.
    public void guard(Context ctx) throws SQLException {
        if (PUBLIC_PATHS.contains(ctx.path())) {
            return;
        }
        Integer person = ctx.sessionAttribute("person");
        if (person != null && stillCounts(ctx, person)) {
            ctx.attribute("mine", new Mine(dataSource, person, vault.of(person)));
            return;
        }
        if (ctx.path().equals("/") || ctx.path().endsWith(".html")) {
            ctx.redirect("/login.html");
            ctx.skipRemainingHandlers();
            return;
        }
        throw new UnauthorizedResponse("Please log in");
    }

    // A password login ends on every device once the password changes, and any login ends with the account
    private boolean stillCounts(Context ctx, int person) throws SQLException {
        return person == UserRepository.OWNER
                ? current().passwordHash().equals(ctx.sessionAttribute("loggedIn"))
                : users.find(person).isPresent();
    }

    public void login(Context ctx) throws SQLException {
        String password = ctx.formParam("password");
        String hash = current().passwordHash();

        if (isLocked(visitor(ctx))) {
            ctx.redirect("/login.html?error=locked");
        } else if (password != null && matches(password, hash, visitor(ctx))) {
            remember(ctx, UserRepository.OWNER, hash);
            ctx.redirect("/");
        } else {
            ctx.redirect("/login.html?error=wrong");
        }
    }

    // For someone Google has already vouched for, other than the person who runs the app.
    // The first time, they need the code from the invite link. Returns false if they can't come in.
    boolean signInGuest(Context ctx, String googleId, String email, String invite) throws SQLException {
        Optional<UserRepository.Person> person = users.findByGoogle(googleId);
        if (person.isEmpty()) {
            person = users.join(googleId, email, invite);
        }
        if (person.isEmpty()) {
            return false;
        }
        remember(ctx, person.get().id(), null);
        return true;
    }

    // For the person who runs the app, once Google has vouched for them
    void signIn(Context ctx) throws SQLException {
        remember(ctx, UserRepository.OWNER, current().passwordHash());
        ctx.sessionAttribute("googleAt", Instant.now());
    }

    private static boolean justUsedGoogle(Context ctx) {
        Instant at = ctx.sessionAttribute("googleAt");
        return at != null && Instant.now().isBefore(at.plus(FRESH));
    }

    // Tells the password page whether it needs to ask for the old one
    public void passwordStatus(Context ctx) {
        ctx.json(Map.of("needsCurrent", !justUsedGoogle(ctx)));
    }

    public void logout(Context ctx) {
        ctx.req().getSession().invalidate();
        ctx.redirect("/login.html");
    }

    // Needs a login and the current password. Answers with a new recovery code.
    public void changePassword(Context ctx) throws SQLException {
        AccountRoutes.ownerOnly(ctx);
        String current = ctx.formParam("current");
        String password = ctx.formParam("password");

        boolean google = justUsedGoogle(ctx); // Google has already shown it is the owner

        if (!google && isLocked(visitor(ctx))) {
            fail(ctx, 429, "Too many tries. Wait a minute, then try again.");
        } else if (!google && (current == null || !matches(current, current().passwordHash(), visitor(ctx)))) {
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

        if (isLocked(visitor(ctx))) {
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
        if (hash == null || !matches(code, hash, visitor(ctx))) {
            return false;
        }
        replace(ctx, password);
        return true;
    }

    private void replace(Context ctx, String password) throws SQLException {
        String code = Passwords.newRecoveryCode();
        String hash = Passwords.hash(password);
        logins.save(new LoginRepository.Login(hash, Passwords.hash(Passwords.tidy(code))));
        remember(ctx, UserRepository.OWNER, hash);
        ctx.json(Map.of("recoveryCode", code));
    }

    private LoginRepository.Login current() throws SQLException {
        return logins.find().orElseGet(() -> new LoginRepository.Login(startingHash, null));
    }

    private static void remember(Context ctx, int person, String hash) {
        ctx.req().getSession(true);
        ctx.req().changeSessionId();
        ctx.req().getSession().setMaxInactiveInterval(THIRTY_DAYS);
        ctx.sessionAttribute("person", person);
        ctx.sessionAttribute("loggedIn", hash);
        ctx.sessionAttribute("googleAt", null);
    }

    private static void fail(Context ctx, int status, String message) {
        ctx.status(status).json(Map.of("message", message));
    }

    // The app only listens on this machine, so this header can only come from the web server in front
    private static String visitor(Context ctx) {
        String forwarded = ctx.header("X-Forwarded-For");
        return forwarded == null ? ctx.ip() : forwarded.substring(forwarded.lastIndexOf(',') + 1).trim();
    }

    private synchronized boolean isLocked(String visitor) {
        Guesses seen = guesses.get(visitor);
        return seen != null && Instant.now().isBefore(seen.lockedUntil());
    }

    // Shared by logging in, changing and recovering, so guesses add up
    private synchronized boolean matches(String guess, String hash, String visitor) {
        if (BCrypt.checkpw(guess, hash)) {
            guesses.remove(visitor);
            return true;
        }
        if (guesses.size() > 10_000) {
            guesses.clear(); // so a flood of visitors can't fill the memory
        }
        Guesses seen = guesses.getOrDefault(visitor, new Guesses(0, Instant.MIN));
        int wrong = seen.wrong() + 1;
        guesses.put(visitor, wrong >= MAX_WRONG_GUESSES
                ? new Guesses(0, Instant.now().plus(LOCK_TIME))
                : new Guesses(wrong, seen.lockedUntil()));
        return false;
    }
}
