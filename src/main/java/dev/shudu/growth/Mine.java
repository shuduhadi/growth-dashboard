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

    Mine(DataSource dataSource, int userId, Vault.Words words) {
        this(userId,
                new YearRepository(dataSource, userId, words),
                new PillarRepository(dataSource, userId, words),
                new GoalRepository(dataSource, userId, words),
                new CheckInRepository(dataSource, userId, words),
                new ReflectionRepository(dataSource, userId, words),
                new EntryRepository(dataSource, userId, words),
                new ProfileRepository(dataSource, userId, words),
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
