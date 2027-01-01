package dev.shudu.growth;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class StreakTest {

    private static LocalDate march(int day) {
        return LocalDate.of(2027, 3, day);
    }

    private static Streak streak(int today, int... days) {
        List<LocalDate> dates = IntStream.of(days).mapToObj(StreakTest::march).toList();
        return Streak.of(dates, march(today));
    }

    @Test
    void countsDaysInARow() {
        assertEquals(new Streak(0, 0), streak(1));
        assertEquals(new Streak(3, 3), streak(3, 1, 2, 3));
        assertEquals(new Streak(3, 3), streak(4, 1, 2, 3)); // today isn't over yet
    }

    @Test
    void forgivesOneMissedDayAWeek() {
        assertEquals(new Streak(4, 4), streak(5, 1, 2, 4, 5));
        assertEquals(new Streak(2, 2), streak(4, 1, 2)); // missed yesterday
        assertEquals(new Streak(8, 8), streak(10, 1, 2, 4, 5, 6, 7, 8, 9)); // missed the 3rd
        assertEquals(new Streak(8, 8), streak(11, 1, 2, 4, 5, 6, 7, 8, 9)); // and the 10th, a week later
    }

    @Test
    void endsAfterARealBreakButKeepsTheBest() {
        assertEquals(new Streak(0, 3), streak(6, 1, 2, 3));
        assertEquals(new Streak(1, 3), streak(6, 1, 2, 3, 6));
        assertEquals(new Streak(1, 3), streak(6, 1, 2, 4, 6)); // two misses in one week
    }
}
