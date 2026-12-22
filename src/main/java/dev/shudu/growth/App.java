package dev.shudu.growth;

import io.javalin.Javalin;
import java.util.Map;
import javax.sql.DataSource;

public class App {

    public static Javalin create(DataSource dataSource) {
        PillarRepository pillars = new PillarRepository(dataSource);

        Javalin app = Javalin.create();
        app.get("/health", ctx -> ctx.json(Map.of("status", "ok")));
        app.get("/years/{year}/pillars", ctx -> {
            int year = ctx.pathParamAsClass("year", Integer.class).get();
            ctx.json(pillars.findByYear(year));
        });
        return app;
    }

    public static void main(String[] args) {
        DataSource dataSource = Database.connect();
        create(dataSource).start(7070);
    }
}