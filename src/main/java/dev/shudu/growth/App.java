package dev.shudu.growth;

import io.javalin.Javalin;
import io.javalin.http.BadRequestResponse;
import io.javalin.http.Context;
import io.javalin.http.NotFoundResponse;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import javax.sql.DataSource;
import org.eclipse.jetty.http.HttpCookie;

public class App {

    private static final int THIRTY_DAYS = 30 * 24 * 60 * 60; // in seconds

    public static Javalin create(DataSource dataSource, String passwordHash) {
        PillarRepository pillars = new PillarRepository(dataSource);
        CheckInRepository checkIns = new CheckInRepository(dataSource);
        GoalRepository goals = new GoalRepository(dataSource);

        Auth auth = new Auth(passwordHash);

        Javalin app = Javalin.create(config -> {
            config.staticFiles.add("/public");
            config.jetty.modifyServletContextHandler(handler -> {
                handler.getSessionHandler().setHttpOnly(true);
                handler.getSessionHandler().setSameSite(HttpCookie.SameSite.LAX);
                handler.getSessionHandler().getSessionCookieConfig().setMaxAge(THIRTY_DAYS);
                handler.getSessionHandler().setMaxInactiveInterval(THIRTY_DAYS);
            });
        });

        app.before(auth::guard);
        app.post("/login", auth::login);
        app.post("/logout", auth::logout);
        app.get("/health", ctx -> ctx.json(Map.of("status", "ok")));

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

        app.post("/goals", ctx -> {
            GoalInput goal = readGoal(ctx, pillars);
            ctx.status(201).json(Map.of("id", goals.add(goal)));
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

    private static LocalDate readDate(String text) {
        try {
            return LocalDate.parse(text == null ? "" : text);
        } catch (DateTimeParseException e) {
            throw new BadRequestResponse("Date must look like 2027-01-01");
        }
    }

    public static void main(String[] args) {
        DataSource dataSource = Database.connect();
        create(dataSource, Database.requireEnv("APP_PASSWORD_HASH")).start("localhost", 7070);
    }
}