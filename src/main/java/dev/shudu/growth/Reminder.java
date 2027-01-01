package dev.shudu.growth;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Once a day, sends a short note through ntfy to everyone who asked for one and has not checked in yet.
// The note never says anything about the person or their plan.
public class Reminder {

    private static final Logger LOG = LoggerFactory.getLogger(Reminder.class);
    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    // topic and time come from .env and are for the person who runs the app
    static void start(DataSource dataSource, String topic, String time) {
        if (topic != null && !topic.isBlank()) {
            try {
                ReminderRepository.addFromEnv(dataSource, topic,
                        LocalTime.parse(time == null || time.isBlank() ? "20:00" : time));
            } catch (SQLException e) {
                LOG.warn("Reminder from .env not saved", e);
            }
        }
        Executors.newSingleThreadScheduledExecutor()
                .scheduleAtFixedRate(() -> sendDue(dataSource), 1, 1, TimeUnit.MINUTES);
    }

    private static void sendDue(DataSource dataSource) {
        LocalDateTime now = LocalDateTime.now();
        try {
            for (ReminderRepository.Due due : ReminderRepository.due(dataSource, now)) {
                if (send(due.topic())) {
                    ReminderRepository.markSent(dataSource, due.userId(), now.toLocalDate());
                }
            }
        } catch (SQLException | RuntimeException e) {
            LOG.warn("Reminders not sent", e); // caught, because the timer stops for good otherwise
        }
    }

    // If it fails it is tried again a minute later, for up to an hour
    private static boolean send(String topic) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create("https://ntfy.sh/" + topic))
                    .header("Title", "Bloom365")
                    .timeout(Duration.ofSeconds(20))
                    .POST(HttpRequest.BodyPublishers.ofString("Two minutes for today's check-in?"))
                    .build();
            return CLIENT.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
        } catch (IOException e) {
            LOG.warn("Reminder not sent", e);
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
