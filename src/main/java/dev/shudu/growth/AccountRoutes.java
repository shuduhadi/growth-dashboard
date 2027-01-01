package dev.shudu.growth;

import io.javalin.Javalin;
import io.javalin.http.ConflictResponse;
import io.javalin.http.Context;
import io.javalin.http.ForbiddenResponse;
import io.javalin.http.NotFoundResponse;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;

// A person's own account, and the invite page for the person who runs the app
public class AccountRoutes {

    record ReminderTime(String at) {}

    public static void add(Javalin app, DataSource dataSource) {
        UserRepository users = new UserRepository(dataSource);

        app.get("/me", ctx -> {
            Mine mine = Mine.of(ctx);
            Map<String, Object> me = new LinkedHashMap<>();
            me.put("runsTheApp", mine.runsTheApp());
            me.put("email", users.find(mine.userId()).map(UserRepository.Person::email).orElse(null));
            ctx.json(me);
        });

        app.delete("/me", ctx -> {
            Mine mine = Mine.of(ctx);
            if (mine.runsTheApp()) {
                throw new ConflictResponse("The person who runs the app can't be deleted here");
            }
            users.delete(mine.userId());
            ctx.req().getSession().invalidate();
            ctx.status(204);
        });

        app.get("/reminder", ctx -> ctx.json(Mine.of(ctx).reminder().find()));

        app.put("/reminder", ctx -> {
            ReminderTime time = ctx.bodyValidator(ReminderTime.class)
                    .check(t -> isTime(t.at()), "a time must look like 20:00")
                    .get();
            Mine.of(ctx).reminder().save(LocalTime.parse(time.at()));
            ctx.json(Mine.of(ctx).reminder().find());
        });

        app.delete("/reminder", ctx -> {
            Mine.of(ctx).reminder().turnOff();
            ctx.status(204);
        });

        app.get("/people", ctx -> {
            ownerOnly(ctx);
            ctx.json(Map.of("people", users.invited(), "most", UserRepository.MOST_PEOPLE));
        });

        app.delete("/people/{id}", ctx -> {
            ownerOnly(ctx);
            int id = ctx.pathParamAsClass("id", Integer.class).get();
            if (id == UserRepository.OWNER || users.find(id).isEmpty()) {
                throw new NotFoundResponse("No such person");
            }
            users.delete(id);
            ctx.status(204);
        });

        app.get("/invite", ctx -> {
            ownerOnly(ctx);
            ctx.json(Map.of("code", users.invite().orElse("")));
        });

        app.post("/invite", ctx -> {
            ownerOnly(ctx);
            ctx.status(201).json(Map.of("code", users.newInvite()));
        });

        app.delete("/invite", ctx -> {
            ownerOnly(ctx);
            users.closeInvite();
            ctx.status(204);
        });
    }

    static void ownerOnly(Context ctx) {
        if (!Mine.of(ctx).runsTheApp()) {
            throw new ForbiddenResponse("Only the person who runs the app can do that");
        }
    }

    private static boolean isTime(String text) {
        try {
            return text != null && text.length() == 5 && LocalTime.parse(text) != null;
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
