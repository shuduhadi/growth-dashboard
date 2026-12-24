package dev.shudu.growth;

import io.javalin.Javalin;
import io.javalin.http.NotFoundResponse;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.sql.DataSource;

// Everything in one year, as one file
public class ExportRoutes {

    public static void add(Javalin app, DataSource dataSource) {
        YearRepository years = new YearRepository(dataSource);
        PillarRepository pillars = new PillarRepository(dataSource);
        GoalRepository goals = new GoalRepository(dataSource);
        CheckInRepository checkIns = new CheckInRepository(dataSource);
        ReflectionRepository reflections = new ReflectionRepository(dataSource);
        EntryRepository entries = new EntryRepository(dataSource);

        app.get("/years/{year}/export", ctx -> {
            int year = SetupRoutes.year(ctx);
            Year plan = years.find(year).orElseThrow(() -> new NotFoundResponse("No plan for " + year));

            Map<String, Object> file = new LinkedHashMap<>();
            file.put("plan", plan);
            file.put("areas", pillars.findByYear(year));
            file.put("goals", goals.findByYear(year));
            file.put("goalsLetGo", goals.findLetGo(year));
            file.put("checkIns", checkIns.findBetween(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31)));
            file.put("timePerArea", checkIns.timePerArea(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31)));
            Map<Integer, Reflection> months = new LinkedHashMap<>();
            for (int month = 1; month <= 12; month++) {
                months.put(month, reflections.find(year, month));
            }
            file.put("months", months);
            Map<String, List<Entry>> lists = new TreeMap<>();
            for (String kind : EntryKinds.KINDS.keySet()) {
                if (!kind.isEmpty()) {
                    lists.put(kind, entries.find(year, kind));
                }
            }
            file.put("lists", lists);

            ctx.header("Content-Disposition", "attachment; filename=growth-" + year + ".json");
            ctx.json(file);
        });
    }
}
