package dev.shudu.growth;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Once a day, if there is no check-in yet, sends a short note to your phone through ntfy.
// The note never says anything about you or your plan.
public class Reminder {

    private static final Logger LOG = LoggerFactory.getLogger(Reminder.class);

    static Duration untilNext(LocalDateTime now, LocalTime at) {
        LocalDateTime next = now.toLocalDate().atTime(at);
        if (!next.isAfter(now)) {
            next = next.plusDays(1);
        }
        return Duration.between(now, next);
    }

    // Does nothing unless a topic is set
    static void start(CheckInRepository checkIns, String topic, String time) {
        if (topic == null || topic.isBlank()) {
            return;
        }
        LocalTime at = LocalTime.parse(time == null || time.isBlank() ? "20:00" : time);
        var timer = Executors.newSingleThreadScheduledExecutor();
        // Checking every minute keeps the time right even after the laptop sleeps
        LocalDateTime[] next = {LocalDateTime.now().plus(untilNext(LocalDateTime.now(), at))};
        timer.scheduleAtFixedRate(() -> {
            LocalDateTime now = LocalDateTime.now();
            if (now.isBefore(next[0])) {
                return;
            }
            boolean onTime = now.isBefore(next[0].plusHours(1));
            next[0] = now.plus(untilNext(now, at));
            if (onTime) {
                send(checkIns, topic);
            }
        }, 1, 1, TimeUnit.MINUTES);
    }

    private static void send(CheckInRepository checkIns, String topic) {
        try {
            if (checkIns.findByDate(LocalDate.now()).isPresent()) {
                return;
            }
            HttpRequest request = HttpRequest.newBuilder(URI.create("https://ntfy.sh/" + topic))
                    .header("Title", "Bloom365")
                    .timeout(Duration.ofSeconds(20))
                    .POST(HttpRequest.BodyPublishers.ofString("Two minutes for today's check-in?"))
                    .build();
            HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.discarding());
        } catch (IOException | SQLException e) {
            LOG.warn("Reminder not sent", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
