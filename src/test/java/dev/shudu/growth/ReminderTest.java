package dev.shudu.growth;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class ReminderTest {

    @Test
    void waitsForTheNextEightOClock() {
        LocalTime eight = LocalTime.of(20, 0);
        assertEquals(Duration.ofHours(2), Reminder.untilNext(LocalDateTime.of(2027, 1, 4, 18, 0), eight));
        assertEquals(Duration.ofHours(24), Reminder.untilNext(LocalDateTime.of(2027, 1, 4, 20, 0), eight));
    }
}
