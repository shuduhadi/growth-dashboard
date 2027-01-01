package dev.shudu.growth;

import io.javalin.Javalin;
import io.javalin.http.BadRequestResponse;
import io.javalin.http.Context;
import io.javalin.http.NotFoundResponse;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.eclipse.jetty.http.HttpCookie;

public class App {

    private static final int THIRTY_DAYS = 30 * 24 * 60 * 60; // in seconds

    public static Javalin create(DataSource dataSource, String passwordHash) {
        return create(dataSource, passwordHash, null, false);
    }

    static Javalin create(DataSource dataSource, String passwordHash, GoogleSignIn google, boolean https) {
        PillarRepository pillars = new PillarRepository(dataSource);
        CheckInRepository checkIns = new CheckInRepository(dataSource);
        GoalRepository goals = new GoalRepository(dataSource);

        YearRepository years = new YearRepository(dataSource);
        ReflectionRepository reflections = new ReflectionRepository(dataSource);

        Auth auth = new Auth(new LoginRepository(dataSource), passwordHash);

        Javalin app = Javalin.create(config -> {
            config.staticFiles.add("/public");
            config.jetty.modifyServletContextHandler(handler -> {
                handler.getSessionHandler().setHttpOnly(true);
                handler.getSessionHandler().getSessionCookieConfig().setSecure(https);
                handler.getSessionHandler().setSameSite(HttpCookie.SameSite.LAX);
                handler.getSessionHandler().getSessionCookieConfig().setMaxAge(THIRTY_DAYS);
                handler.getSessionHandler().setMaxInactiveInterval(THIRTY_DAYS);
            });
        });

        app.before(ctx -> {
            ctx.header("X-Content-Type-Options", "nosniff");
            ctx.header("X-Frame-Options", "DENY");
            ctx.header("Referrer-Policy", "same-origin");
        });
        app.before(auth::guard);
        app.post("/login", auth::login);
        app.post("/logout", auth::logout);
        app.get("/password/status", auth::passwordStatus);
        app.post("/password", auth::changePassword);
        app.post("/recover", auth::recover);
        app.get("/google/status", ctx -> ctx.json(Map.of("enabled", google != null)));
        if (google != null) {
            app.get("/google/login", google::start);
            app.get("/google/callback", ctx -> google.finish(ctx, auth));
        }
        String name = Objects.toString(System.getenv("GREETING_NAME"), "").strip();
        app.get("/greeting", ctx -> ctx.json(Map.of("name", name)));
        app.get("/health", ctx -> ctx.json(Map.of("status", "ok")));

        SetupRoutes.add(app, dataSource);
        EntryRoutes.add(app, dataSource);
        ExportRoutes.add(app, dataSource);

        app.get("/years/{year}/scores", ctx -> {
            int year = ctx.pathParamAsClass("year", Integer.class).get();
            ctx.json(reflections.scoresForYear(year));
        });

        app.get("/reflections/{year}/{month}", ctx -> {
            int year = ctx.pathParamAsClass("year", Integer.class).get();
            ctx.json(reflections.find(year, readMonth(ctx)));
        });

        app.put("/reflections/{year}/{month}", ctx -> {
            int year = ctx.pathParamAsClass("year", Integer.class).get();
            int month = readMonth(ctx);
            if (years.find(year).isEmpty()) {
                throw new NotFoundResponse("No plan for " + year);
            }

            Reflection reflection = ctx.bodyValidator(Reflection.class)
                    .check(r -> Stream.of(r.proud(), r.challenged(), r.learned(), r.focus())
                            .allMatch(text -> text == null || text.length() <= 2000),
                            "answers must be 2000 characters or fewer")
                    .check(r -> r.scores() != null && r.scores().values().stream()
                            .allMatch(s -> s != null && s >= 1 && s <= 5), "scores must be 1 to 5")
                    .get();

            Set<Integer> inPlan = pillars.findByYear(year).stream().map(Pillar::id).collect(Collectors.toSet());
            if (!inPlan.containsAll(reflection.scores().keySet())) {
                throw new BadRequestResponse("That pillar is not in the " + year + " plan");
            }

            reflections.save(year, month, reflection);
            ctx.json(reflection);
        });

        app.get("/years/{year}/pillars", ctx -> {
            int year = ctx.pathParamAsClass("year", Integer.class).get();
            ctx.json(pillars.findByYear(year));
        });

        app.put("/check-ins/{date}", ctx -> {
            LocalDate date = readDate(ctx.pathParam("date"));
            CheckIn checkIn = ctx.bodyValidator(CheckIn.class)
                    .check(c -> c.minutes() >= 0 && c.minutes() <= 1440, "minutes must be 0 to 1440")
                    .check(c -> c.note() == null || c.note().length() <= 500, "note must be 500 characters or fewer")
                    .get();

            if (checkIn.pillarId() != null
                    && pillars.findByYear(date.getYear()).stream().noneMatch(p -> p.id() == checkIn.pillarId())) {
                throw new BadRequestResponse("That pillar is not in the " + date.getYear() + " plan");
            }

            checkIns.save(date, checkIn);
            ctx.json(checkIn);
        });

        app.get("/check-ins/{date}", ctx -> {
            LocalDate date = readDate(ctx.pathParam("date"));
            ctx.json(checkIns.findByDate(date)
                    .orElseThrow(() -> new NotFoundResponse("No check-in for " + date)));
        });

        app.get("/time", ctx -> {
            LocalDate from = readDate(ctx.queryParam("from"));
            LocalDate to = readDate(ctx.queryParam("to"));
            ctx.json(checkIns.timePerArea(from, to));
        });

        app.get("/check-ins", ctx -> {
            LocalDate from = readDate(ctx.queryParam("from"));
            LocalDate to = readDate(ctx.queryParam("to"));
            ctx.json(checkIns.findBetween(from, to));
        });

        app.get("/years/{year}/goals", ctx -> {
            int year = ctx.pathParamAsClass("year", Integer.class).get();
            ctx.json(goals.findByYear(year));
        });

        app.get("/years/{year}/goals/let-go", ctx -> {
            int year = ctx.pathParamAsClass("year", Integer.class).get();
            ctx.json(goals.findLetGo(year));
        });

        app.post("/goals", ctx -> {
            GoalInput goal = readGoal(ctx, pillars);
            ctx.status(201).json(Map.of("id", goals.add(goal)));
        });

        app.post("/goals/{id}/carry", ctx -> {
            int id = ctx.pathParamAsClass("id", Integer.class).get();
            Carry to = ctx.bodyValidator(Carry.class)
                    .check(c -> c.pillarId() != null && (c.month() == null || (c.month() >= 1 && c.month() <= 12)),
                            "pick an area and a month")
                    .get();
            if (!pillars.exists(to.pillarId()) || !goals.carry(id, to)) {
                throw new NotFoundResponse("Nothing to carry over");
            }
            ctx.status(201);
        });

        app.put("/goals/{id}", ctx -> {
            int id = ctx.pathParamAsClass("id", Integer.class).get();
            GoalInput goal = readGoal(ctx, pillars);
            if (!goals.update(id, goal)) {
                throw new NotFoundResponse("No goal with id " + id);
            }
            ctx.json(goal);
        });

        return app;
    }

    private static GoalInput readGoal(Context ctx, PillarRepository pillars) throws SQLException {
        GoalInput goal = ctx.bodyValidator(GoalInput.class)
                .check(g -> g.title() != null && !g.title().isBlank() && g.title().length() <= 200,
                        "title must be 1 to 200 characters")
                .check(g -> g.month() == null || (g.month() >= 1 && g.month() <= 12), "month must be 1 to 12")
                .check(g -> g.pillarId() != null, "pick an area")
                .get();

        if (!pillars.exists(goal.pillarId())) {
            throw new BadRequestResponse("That area is not in any plan");
        }
        return goal;
    }

    private static int readMonth(Context ctx) {
        return ctx.pathParamAsClass("month", Integer.class)
                .check(m -> m >= 1 && m <= 12, "month must be 1 to 12")
                .get();
    }

    private static LocalDate readDate(String text) {
        try {
            return LocalDate.parse(text == null ? "" : text);
        } catch (DateTimeParseException e) {
            throw new BadRequestResponse("Date must look like 2027-01-01");
        }
    }

    public static void main(String[] args) {
        DataSource dataSource = Database.connect();
        create(dataSource, Database.requireEnv("APP_PASSWORD_HASH"), GoogleSignIn.fromEnv(System.getenv()),
                String.valueOf(System.getenv("APP_URL")).startsWith("https://"))
                .start("localhost", 7070);
        Reminder.start(new CheckInRepository(dataSource), System.getenv("NTFY_TOPIC"), System.getenv("REMINDER_TIME"));
    }
}