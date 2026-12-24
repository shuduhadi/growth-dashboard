package dev.shudu.growth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.javalin.Javalin;
import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mindrot.jbcrypt.BCrypt;
import org.postgresql.ds.PGSimpleDataSource;

// Runs the real app against a real, empty database
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class AppTest {

    private static final String PASSWORD = "a-test-password";

    private Javalin app;
    private HttpClient client;

    @BeforeEach
    void start() throws Exception {
        String url = System.getenv("TEST_DB_URL");
        // Every test wipes the database, so never let it be the real one
        assertTrue(url.split("[?]")[0].endsWith("_test"), "TEST_DB_URL must end in _test");

        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(url);
        dataSource.setUser(System.getenv("DB_USER"));
        dataSource.setPassword(System.getenv("DB_PASSWORD"));

        Flyway flyway = Flyway.configure().dataSource(dataSource).cleanDisabled(false).load();
        flyway.clean();
        flyway.migrate();
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO years (year, title) VALUES (2027, 'My 2027')");
            statement.execute("INSERT INTO areas (name) VALUES ('Faith')");
            statement.execute("INSERT INTO pillars (year_id, area_id, name, position) VALUES (1, 1, 'Quiet time', 1)");
        }

        app = App.create(dataSource, BCrypt.hashpw(PASSWORD, BCrypt.gensalt(4))).start("localhost", 0);
        client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    }

    @AfterEach
    void stop() {
        app.stop();
    }

    @Test
    void needsALogin() throws Exception {
        assertEquals(401, send("GET", "/years/2027", null).statusCode());
        logIn("wrong-password");
        assertEquals(401, send("GET", "/years/2027", null).statusCode());
        logIn(PASSWORD);
        assertTrue(send("GET", "/years/2027", null).body().contains("My 2027"));
    }

    @Test
    void savesACheckIn() throws Exception {
        logIn(PASSWORD);
        String body = """
                {"devotional": true, "pillarId": 1, "minutes": 30, "note": "Good day"}""";
        assertEquals(200, send("PUT", "/check-ins/2027-01-14", body).statusCode());
        assertTrue(send("GET", "/check-ins/2027-01-14", null).body().contains("Good day"));
        assertEquals(400, send("PUT", "/check-ins/2027-01-14", "{\"minutes\": 5000}").statusCode());
    }

    @Test
    void addsAndTicksAGoal() throws Exception {
        logIn(PASSWORD);
        assertEquals(201, send("POST", "/goals", "{\"pillarId\": 1, \"month\": 1, \"title\": \"Read\"}").statusCode());
        send("PUT", "/goals/1", "{\"pillarId\": 1, \"month\": 1, \"title\": \"Read\", \"done\": true}");
        assertTrue(send("GET", "/years/2027/goals", null).body().contains("\"done\":true"));
    }

    @Test
    void savesAReflection() throws Exception {
        logIn(PASSWORD);
        String body = """
                {"proud": "I kept going", "scores": {"1": 4}}""";
        assertEquals(200, send("PUT", "/reflections/2027/1", body).statusCode());
        String saved = send("GET", "/reflections/2027/1", null).body();
        assertTrue(saved.contains("I kept going"));
        assertTrue(saved.contains("\"1\":4"));
        assertEquals(400, send("PUT", "/reflections/2027/1", "{\"scores\": {\"1\": 9}}").statusCode());
        assertEquals(400, send("PUT", "/reflections/2027/1", "{\"scores\": {\"99\": 3}}").statusCode());
    }

    @Test
    void copiesAYearOnce() throws Exception {
        logIn(PASSWORD);
        assertEquals(201, send("POST", "/years/2027/copy", "{}").statusCode());
        assertTrue(send("GET", "/years/2028", null).body().contains("My 2028"));
        assertTrue(send("GET", "/years/2028/pillars", null).body().contains("Quiet time"));
        assertEquals(409, send("POST", "/years/2027/copy", "{}").statusCode());
    }

    private void logIn(String password) throws IOException, InterruptedException {
        client.send(request("/login")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("password=" + password))
                .build(), HttpResponse.BodyHandlers.discarding());
    }

    private HttpResponse<String> send(String method, String path, String json)
            throws IOException, InterruptedException {
        HttpRequest.BodyPublisher body = json == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json);
        return client.send(request(path).header("Content-Type", "application/json").method(method, body).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + app.port() + path));
    }
}
