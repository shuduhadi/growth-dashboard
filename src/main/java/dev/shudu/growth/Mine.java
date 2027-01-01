package dev.shudu.growth;

import io.javalin.http.Context;
import io.javalin.http.UnauthorizedResponse;
import javax.sql.DataSource;

// One person's data. Each repository here only ever reads or changes what belongs to them,
// so a route can't reach anyone else's.
public record Mine(
        int userId,
        YearRepository years,
        PillarRepository pillars,
        GoalRepository goals,
        CheckInRepository checkIns,
        ReflectionRepository reflections,
        EntryRepository entries,
        ProfileRepository profile,
        ReminderRepository reminder) {

    Mine(DataSource dataSource, int userId) {
        this(userId,
                new YearRepository(dataSource, userId),
                new PillarRepository(dataSource, userId),
                new GoalRepository(dataSource, userId),
                new CheckInRepository(dataSource, userId),
                new ReflectionRepository(dataSource, userId),
                new EntryRepository(dataSource, userId),
                new ProfileRepository(dataSource, userId),
                new ReminderRepository(dataSource, userId));
    }

    // Set by Auth.guard once it knows who is asking
    static Mine of(Context ctx) {
        Mine mine = ctx.attribute("mine");
        if (mine == null) {
            throw new UnauthorizedResponse("Please log in");
        }
        return mine;
    }

    boolean runsTheApp() {
        return userId == UserRepository.OWNER;
    }
}
