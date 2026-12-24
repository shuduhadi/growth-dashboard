package dev.shudu.growth;

import io.javalin.Javalin;
import io.javalin.http.BadRequestResponse;
import io.javalin.http.ConflictResponse;
import io.javalin.http.Context;
import io.javalin.http.NotFoundResponse;
import java.sql.SQLException;
import java.util.Map;
import java.util.stream.Stream;
import javax.sql.DataSource;

// Years and their areas
public class SetupRoutes {

    public static void add(Javalin app, DataSource dataSource) {
        YearRepository years = new YearRepository(dataSource);
        PillarRepository pillars = new PillarRepository(dataSource);

        app.get("/years", ctx -> ctx.json(years.all()));

        app.get("/years/{year}", ctx -> {
            int year = year(ctx);
            ctx.json(years.find(year).orElseThrow(() -> new NotFoundResponse("No plan for " + year)));
        });

        app.post("/years", ctx -> {
            NewYear request = ctx.bodyValidator(NewYear.class)
                    .check(r -> r.year() != null && r.year() >= 2000 && r.year() <= 2200, "pick a year")
                    .get();
            if (request.from() != null && years.find(request.from()).isEmpty()) {
                throw new NotFoundResponse("No plan for " + request.from());
            }
            if (!years.create(request)) {
                throw new ConflictResponse(request.year() + " already has a plan");
            }
            ctx.status(201).json(Map.of("year", request.year()));
        });

        app.put("/years/{year}", ctx -> {
            int year = existing(ctx, years);
            Year changes = ctx.bodyValidator(Year.class)
                    .check(y -> Stream.of(y.title(), y.principle()).allMatch(t -> fits(t, 200)),
                            "title and principle must be 200 characters or fewer")
                    .check(y -> Stream.of(y.vision(), y.mission(), y.letter()).allMatch(t -> fits(t, 5000)),
                            "that text is too long")
                    .check(y -> y.quarters() != null && y.quarters().size() == 4 && y.quarters().stream()
                                    .allMatch(q -> q != null && fits(q.theme(), 200) && fits(q.focus(), 200)),
                            "send four quarters of 200 characters or fewer")
                    .get();
            years.save(year, changes);
            ctx.status(204);
        });

        app.post("/years/{year}/areas", ctx -> {
            int year = existing(ctx, years);
            String name = areaName(ctx);
            if (!pillars.add(year, name)) {
                throw new ConflictResponse("You already have " + name);
            }
            ctx.status(201);
        });

        app.put("/years/{year}/areas/order", ctx -> {
            Order order = ctx.bodyValidator(Order.class)
                    .check(o -> o.ids() != null && o.ids().stream().allMatch(id -> id != null), "send the ids")
                    .get();
            pillars.reorder(year(ctx), order.ids());
            ctx.status(204);
        });

        app.put("/areas/{id}", ctx -> {
            int id = ctx.pathParamAsClass("id", Integer.class).get();
            int year = pillarYear(pillars, id);
            String name = areaName(ctx);
            if (pillars.nameTaken(year, name, id)) {
                throw new ConflictResponse("You already have " + name);
            }
            pillars.rename(id, name);
            ctx.status(204);
        });

        app.delete("/areas/{id}", ctx -> {
            int id = ctx.pathParamAsClass("id", Integer.class).get();
            pillarYear(pillars, id);
            pillars.remove(id);
            ctx.status(204);
        });
    }

    static int year(Context ctx) {
        return ctx.pathParamAsClass("year", Integer.class).get();
    }

    private static int existing(Context ctx, YearRepository years) throws SQLException {
        int year = year(ctx);
        if (years.find(year).isEmpty()) {
            throw new NotFoundResponse("No plan for " + year);
        }
        return year;
    }

    private static int pillarYear(PillarRepository pillars, int id) throws SQLException {
        return pillars.yearOf(id).orElseThrow(() -> new NotFoundResponse("No area with id " + id));
    }

    private static String areaName(Context ctx) {
        String name = ctx.bodyAsClass(AreaName.class).name();
        if (name == null || name.isBlank() || name.strip().length() > 40) {
            throw new BadRequestResponse("an area name must be 1 to 40 characters");
        }
        return name.strip();
    }

    static boolean fits(String text, int max) {
        return text == null || text.length() <= max;
    }
}
