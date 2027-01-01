package dev.shudu.growth;

import java.time.LocalDate;
import java.util.List;

import static java.time.temporal.ChronoUnit.DAYS;

// How many days you checked in without a real break. One missed day a week is forgiven.
public record Streak(int current, int best) {

    // The dates must be in order, with none after today
    static Streak of(List<LocalDate> dates, LocalDate today) {
        int run = 0;
        int best = 0;
        LocalDate last = null;
        LocalDate lastMissed = null;

        for (LocalDate date : dates) {
            if (last != null && DAYS.between(last, date) > 1) {
                if (forgiven(last, date, lastMissed)) {
                    lastMissed = last.plusDays(1);
                } else {
                    run = 0;
                    lastMissed = null;
                }
            }
            run++;
            best = Math.max(best, run);
            last = date;
        }

        // Today isn't missed until it is over
        boolean alive = last != null && (DAYS.between(last, today) <= 1 || forgiven(last, today, lastMissed));
        return new Streak(alive ? run : 0, best);
    }

    private static boolean forgiven(LocalDate last, LocalDate next, LocalDate lastMissed) {
        return DAYS.between(last, next) == 2
                && (lastMissed == null || DAYS.between(lastMissed, last.plusDays(1)) >= 7);
    }
}
