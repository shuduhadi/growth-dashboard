package dev.shudu.growth;

import io.javalin.Javalin;
import io.javalin.http.BadRequestResponse;
import io.javalin.http.NotFoundResponse;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import javax.sql.DataSource;

public class App {

    public static Javalin create(DataSource dataSource) {
        PillarRepository pillars = new PillarRepository(dataSource);
        CheckInRepository checkIns = new CheckInRepository(dataSource);

        Javalin app = Javalin.create(config -> config.staticFiles.add("/public"));

        app.get("/health", ctx -> ctx.json(Map.of("status", "ok")));

        app.get("/years/{year}/pillars", ctx -> {
            int year = ctx.pathParamAsClass("year", Integer.class).get();
            ctx.json(pillars.findByYear(year));
        });

        // Save one day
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

        // Read one day
        app.get("/check-ins/{date}", ctx -> {
            LocalDate date = readDate(ctx.pathParam("date"));
            ctx.json(checkIns.findByDate(date)
                    .orElseThrow(() -> new NotFoundResponse("No check-in for " + date)));
        });

        // Read many days, for the calendar and notes
        app.get("/check-ins", ctx -> {
            LocalDate from = readDate(ctx.queryParam("from"));
            LocalDate to = readDate(ctx.queryParam("to"));
            ctx.json(checkIns.findBetween(from, to));
        });

        // Minutes per area, for the chart
        app.get("/time", ctx -> {
            LocalDate from = readDate(ctx.queryParam("from"));
            LocalDate to = readDate(ctx.queryParam("to"));
            ctx.json(checkIns.timePerArea(from, to));
        });

        return app;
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
        create(dataSource).start("localhost", 7070);
    }
}