package dev.shudu.growth;

import io.javalin.Javalin;
import io.javalin.http.BadRequestResponse;
import io.javalin.http.Context;
import io.javalin.http.NotFoundResponse;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import javax.sql.DataSource;

public class App {

    public static Javalin create(DataSource dataSource) {
        PillarRepository pillars = new PillarRepository(dataSource);
        CheckInRepository checkIns = new CheckInRepository(dataSource);

        Javalin app = Javalin.create();
        app.get("/health", ctx -> ctx.json(Map.of("status", "ok")));

        app.get("/years/{year}/pillars", ctx -> {
            int year = ctx.pathParamAsClass("year", Integer.class).get();
            ctx.json(pillars.findByYear(year));
        });

        app.put("/check-ins/{date}", ctx -> {
            LocalDate date = readDate(ctx);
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
            LocalDate date = readDate(ctx);
            ctx.json(checkIns.findByDate(date)
                    .orElseThrow(() -> new NotFoundResponse("No check-in for " + date)));
        });

        return app;
    }

    private static LocalDate readDate(Context ctx) {
        try {
            return LocalDate.parse(ctx.pathParam("date"));
        } catch (DateTimeParseException e) {
            throw new BadRequestResponse("Date must look like 2027-01-01");
        }
    }

    public static void main(String[] args) {
        DataSource dataSource = Database.connect();
        create(dataSource).start("localhost", 7070);
    }
}