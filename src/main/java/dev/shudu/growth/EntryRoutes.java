package dev.shudu.growth;

import io.javalin.Javalin;
import io.javalin.http.BadRequestResponse;
import io.javalin.http.Context;
import io.javalin.http.NotFoundResponse;
import java.util.Map;

public class EntryRoutes {

    public static void add(Javalin app) {
        app.get("/years/{year}/entries/{kind}", ctx ->
                ctx.json(Mine.of(ctx).entries().find(SetupRoutes.year(ctx), kind(ctx.pathParam("kind")))));

        app.post("/years/{year}/entries/{kind}", ctx -> {
            String kind = kind(ctx.pathParam("kind"));
            int id = Mine.of(ctx).entries().add(SetupRoutes.year(ctx), kind, data(ctx, kind))
                    .orElseThrow(() -> new NotFoundResponse("No plan for that year"));
            ctx.status(201).json(Map.of("id", id));
        });

        app.put("/years/{year}/entries/{kind}/order", ctx -> {
            Order order = ctx.bodyValidator(Order.class)
                    .check(o -> o.ids() != null && o.ids().stream().allMatch(id -> id != null), "send the ids")
                    .get();
            Mine.of(ctx).entries().reorder(SetupRoutes.year(ctx), order.ids());
            ctx.status(204);
        });

        app.put("/entries/{id}", ctx -> {
            int id = ctx.pathParamAsClass("id", Integer.class).get();
            String kind = Mine.of(ctx).entries().kindOf(id).orElseThrow(() -> new NotFoundResponse("No entry " + id));
            Mine.of(ctx).entries().update(id, data(ctx, kind));
            ctx.status(204);
        });

        app.delete("/entries/{id}", ctx -> {
            Mine.of(ctx).entries().remove(ctx.pathParamAsClass("id", Integer.class).get());
            ctx.status(204);
        });
    }

    private static String kind(String kind) {
        if (!EntryKinds.KINDS.containsKey(kind)) {
            throw new NotFoundResponse("No such list");
        }
        return kind;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> data(Context ctx, String kind) {
        Map<String, Object> data = ctx.bodyValidator(Map.class).get();
        String problem = EntryKinds.problem(kind, data);
        if (problem != null) {
            throw new BadRequestResponse(problem);
        }
        return data;
    }
}
