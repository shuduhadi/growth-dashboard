package dev.shudu.growth;

import io.javalin.Javalin;
import java.util.Map;

public class App {

    public static Javalin create() {
        Javalin app = Javalin.create();
        app.get("/health", ctx -> ctx.json(Map.of("status", "ok")));
        return app;
    }

    public static void main(String[] args) {
        Database.connect();
        create().start(7070);
    }
}