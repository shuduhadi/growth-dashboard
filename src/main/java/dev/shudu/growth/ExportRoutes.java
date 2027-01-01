package dev.shudu.growth;

import io.javalin.Javalin;
import io.javalin.http.NotFoundResponse;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.sql.DataSource;

// Everything a person has saved, as one file: a single year, or all of it
public class ExportRoutes {

    public static void add(Javalin app, DataSource dataSource) {
        UserRepository users = new UserRepository(dataSource);

        app.get("/years/{year}/export", ctx -> {
            int year = SetupRoutes.year(ctx);
            Mine mine = Mine.of(ctx);
            if (mine.years().find(year).isEmpty()) {
                throw new NotFoundResponse("No plan for " + year);
            }
            ctx.header("Content-Disposition", "attachment; filename=growth-" + year + ".json");
            ctx.json(everythingIn(year, mine));
        });

        app.get("/export", ctx -> {
            Mine mine = Mine.of(ctx);
            Map<String, Object> file = new LinkedHashMap<>();
            file.put("account", users.find(mine.userId()).orElseThrow());
            file.put("profile", mine.profile().find());
            file.put("reminder", mine.reminder().find());
            Map<Integer, Object> years = new LinkedHashMap<>();
            for (int year : mine.years().all()) {
                years.put(year, everythingIn(year, mine));
            }
            file.put("years", years);

            ctx.header("Content-Disposition", "attachment; filename=bloom365.json");
            ctx.json(file);
        });
    }

    private static Map<String, Object> everythingIn(int year, Mine mine) throws SQLException {
        LocalDate first = LocalDate.of(year, 1, 1);
        LocalDate last = LocalDate.of(year, 12, 31);

        Map<String, Object> file = new LinkedHashMap<>();
        file.put("plan", mine.years().find(year).orElseThrow());
        file.put("areas", mine.pillars().findByYear(year));
        file.put("goals", mine.goals().findByYear(year));
        file.put("goalsLetGo", mine.goals().findLetGo(year));
        file.put("checkIns", mine.checkIns().findBetween(first, last));
        file.put("timePerArea", mine.checkIns().timePerArea(first, last));
        Map<Integer, Reflection> months = new LinkedHashMap<>();
        for (int month = 1; month <= 12; month++) {
            months.put(month, mine.reflections().find(year, month));
        }
        file.put("months", months);
        Map<String, List<Entry>> lists = new TreeMap<>();
        for (String kind : EntryKinds.KINDS.keySet()) {
            lists.put(kind, mine.entries().find(year, kind));
        }
        file.put("lists", lists);
        return file;
    }
}
