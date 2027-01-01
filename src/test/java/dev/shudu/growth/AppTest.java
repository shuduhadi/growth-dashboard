package dev.shudu.growth;

import java.util.Base64;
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
    private static final Vault VAULT = new Vault("dGVzdC1vbmx5LXRlc3Qtb25seS10ZXN0LW9ubHktMTI=");

    private Javalin app;
    private HttpClient client;

    private PGSimpleDataSource dataSource;

    @BeforeEach
    void start() throws Exception {
        String url = System.getenv("TEST_DB_URL");
        // Every test wipes the database, so never let it be the real one
        assertTrue(url.split("[?]")[0].endsWith("_test"), "TEST_DB_URL must end in _test");

        dataSource = new PGSimpleDataSource();
        dataSource.setUrl(url);
        dataSource.setUser(System.getenv("DB_USER"));
        dataSource.setPassword(System.getenv("DB_PASSWORD"));

        Flyway flyway = Flyway.configure().dataSource(dataSource).cleanDisabled(false).load();
        flyway.clean();
        flyway.migrate();
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO years (user_id, year, title) VALUES (1, 2027, 'My 2027')");
            statement.execute("INSERT INTO areas (user_id, name) VALUES (1, 'Faith')");
            statement.execute("INSERT INTO pillars (year_id, area_id, name, position) VALUES (1, 1, 'Quiet time', 1)");
        }

        app = App.create(dataSource, VAULT, BCrypt.hashpw(PASSWORD, BCrypt.gensalt(4))).start("localhost", 0);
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
    void startsAYearInOneStep() throws Exception {
        logIn(PASSWORD);
        String empty = """
                {"year": 2031, "from": null, "words": false, "areas": false, "goals": false, "schedule": false, "habits": false, "categories": false}""";
        assertEquals(201, send("POST", "/years", empty).statusCode());
        assertEquals("[]", send("GET", "/years/2031/pillars", null).body());
    }

    @Test
    void savesYourNameAndBirthday() throws Exception {
        assertEquals(401, send("GET", "/profile", null).statusCode());
        logIn(PASSWORD);
        assertTrue(send("GET", "/profile", null).body().contains("\"name\":\"\""));
        assertEquals(204, send("PUT", "/profile", "{\"name\": \" Sam \", \"birthday\": \"2000-02-29\"}").statusCode());
        String saved = send("GET", "/profile", null).body();
        assertTrue(saved.contains("\"name\":\"Sam\""));
        assertTrue(saved.contains("2000-02-29"));
        assertEquals(400, send("PUT", "/profile", "{\"name\": \"\"}").statusCode());
        assertEquals(400, send("PUT", "/profile", "{\"name\": \"Sam\", \"birthday\": \"2999-01-01\"}").statusCode());
        assertEquals(400, send("PUT", "/profile", "{\"name\": \"Sam\", \"birthday\": \"soon\"}").statusCode());
    }

    @Test
    void savesYourColours() throws Exception {
        for (String path : new String[] {"/colours.css", "/icon.svg", "/logo-dots.svg", "/logo-centre.svg", "/app.webmanifest"}) {
            assertEquals(200, send("GET", path, null).statusCode(), path); // the login page needs these
        }
        assertEquals(401, send("PUT", "/profile/colours", "{\"colours\": \"dusk\"}").statusCode());
        logIn(PASSWORD);
        assertTrue(send("GET", "/profile", null).body().contains("\"colours\":\"ember\""));
        assertEquals(204, send("PUT", "/profile/colours", "{\"colours\": \"dusk\"}").statusCode());
        assertEquals(400, send("PUT", "/profile/colours", "{\"colours\": \"plaid\"}").statusCode());
        send("PUT", "/profile", "{\"name\": \"Sam\"}");
        assertTrue(send("GET", "/profile", null).body().contains("\"faith\":true"));
        send("PUT", "/profile", "{\"name\": \"Sam\", \"faith\": false}");
        send("PUT", "/profile", "{\"name\": \"Sam\"}"); // not mentioned, so it stays off
        assertTrue(send("GET", "/profile", null).body().contains("\"faith\":false"));
        String saved = send("GET", "/profile", null).body();
        assertTrue(saved.contains("\"colours\":\"dusk\""));
        assertTrue(saved.contains("Sam"));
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
    void countsTheStreak() throws Exception {
        assertEquals(401, send("GET", "/streak?today=2027-01-15", null).statusCode());
        logIn(PASSWORD);
        send("PUT", "/check-ins/2027-01-13", "{\"minutes\": 5}");
        send("PUT", "/check-ins/2027-01-14", "{\"minutes\": 5}");
        assertEquals("{\"current\":2,\"best\":2}", send("GET", "/streak?today=2027-01-15", null).body());
        assertEquals("{\"current\":0,\"best\":2}", send("GET", "/streak?today=2027-01-20", null).body());
        assertEquals(400, send("GET", "/streak?today=soon", null).statusCode());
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
    void startsAYearWithOnlyWhatWasAskedFor() throws Exception {
        logIn(PASSWORD);
        send("POST", "/goals", "{\"pillarId\": 1, \"month\": 12, \"title\": \"Read\"}");
        send("PUT", "/check-ins/2027-01-14", "{\"pillarId\": 1, \"minutes\": 30}");

        String copy = "{\"year\": 2028, \"from\": 2027, \"words\": true, \"areas\": true, \"goals\": true}";
        assertEquals(201, send("POST", "/years", copy).statusCode());
        assertEquals(409, send("POST", "/years", copy).statusCode());

        assertTrue(send("GET", "/years/2028", null).body().contains("My 2028"));
        assertTrue(send("GET", "/years/2028/pillars", null).body().contains("Faith"));
        assertTrue(send("GET", "/years/2028/goals", null).body().contains("Read"));
        assertTrue(send("GET", "/years/2027/goals", null).body().contains("\"carried\":true"));
        assertTrue(send("GET", "/time?from=2028-01-01&to=2028-12-31", null).body().contains("\"minutes\":0"));
    }

    @Test
    void savesTheYearSetup() throws Exception {
        logIn(PASSWORD);
        String body = """
                {"title": "Build", "vision": "Calm", "letter": "Hello", "quarters":
                 [{"theme": "Start"}, {}, {}, {"focus": "Rest"}]}""";
        assertEquals(204, send("PUT", "/years/2027", body).statusCode());
        String saved = send("GET", "/years/2027", null).body();
        assertTrue(saved.contains("Calm") && saved.contains("Start") && saved.contains("Rest"));
        assertEquals(404, send("PUT", "/years/1999", body).statusCode());
    }

    @Test
    void changingOneYearsAreasLeavesOthersAlone() throws Exception {
        logIn(PASSWORD);
        send("POST", "/years", "{\"year\": 2028, \"from\": 2027, \"areas\": true}");
        assertEquals(204, send("PUT", "/areas/2", "{\"name\": \"Prayer\"}").statusCode());
        assertEquals(201, send("POST", "/years/2028/areas", "{\"name\": \"Health\"}").statusCode());
        assertEquals(409, send("POST", "/years/2028/areas", "{\"name\": \"health\"}").statusCode());
        assertEquals(204, send("PUT", "/years/2028/areas/order", "{\"ids\": [3, 2]}").statusCode());

        String next = send("GET", "/years/2028/pillars", null).body();
        assertTrue(next.indexOf("Health") < next.indexOf("Prayer"));
        assertTrue(send("GET", "/years/2027/pillars", null).body().contains("\"area\":\"Faith\""));

        assertEquals(204, send("DELETE", "/areas/2", null).statusCode());
        assertTrue(!send("GET", "/years/2028/pillars", null).body().contains("Prayer"));
        assertTrue(send("GET", "/years/2027/pillars", null).body().contains("Faith"));
    }

    @Test
    void addsEditsOrdersAndRemovesEntries() throws Exception {
        logIn(PASSWORD);
        String list = "/years/2027/entries/task";
        assertEquals(201, send("POST", list, "{\"date\": \"2027-01-04\", \"text\": \"First\"}").statusCode());
        assertEquals(201, send("POST", list, "{\"text\": \"Second\"}").statusCode());
        assertEquals(204, send("PUT", "/entries/1", "{\"text\": \"Changed\", \"done\": true}").statusCode());
        assertEquals(204, send("PUT", list + "/order", "{\"ids\": [2, 1]}").statusCode());
        String saved = send("GET", list, null).body();
        assertTrue(saved.indexOf("Second") < saved.indexOf("Changed"));
        assertEquals(204, send("DELETE", "/entries/2", null).statusCode());
        assertTrue(!send("GET", list, null).body().contains("Second"));

        assertEquals(400, send("POST", list, "{\"date\": \"tomorrow\"}").statusCode());
        assertEquals(400, send("POST", list, "{\"secret\": \"x\"}").statusCode());
        assertEquals(404, send("POST", "/years/2027/entries/nothing", "{}").statusCode());
        assertEquals(404, send("POST", "/years/1999/entries/task", "{}").statusCode());
    }

    @Test
    void bringsTheWeeklyScheduleIntoANewYear() throws Exception {
        logIn(PASSWORD);
        send("POST", "/years/2027/entries/weekday", "{\"day\": 0, \"focus\": \"Study\"}");
        send("POST", "/years/2027/entries/task", "{\"text\": \"Old task\"}");
        send("POST", "/years", "{\"year\": 2028, \"from\": 2027, \"schedule\": true}");
        assertTrue(send("GET", "/years/2028/entries/weekday", null).body().contains("Study"));
        assertEquals("[]", send("GET", "/years/2028/entries/task", null).body());
    }

    @Test
    void bringsHabitsIntoANewYearWithoutTheirTicks() throws Exception {
        logIn(PASSWORD);
        send("POST", "/years/2027/entries/habit",
                "{\"name\": \"Read\", \"perWeek\": 5, \"done\": [\"2027-01-04\"]}");
        send("POST", "/years", "{\"year\": 2028, \"from\": 2027, \"habits\": true}");
        String next = send("GET", "/years/2028/entries/habit", null).body();
        assertTrue(next.contains("Read") && !next.contains("2027-01-04"));
        assertTrue(send("GET", "/years/2027/entries/habit", null).body().contains("2027-01-04"));
    }

    @Test
    void savesAJournalEntry() throws Exception {
        logIn(PASSWORD);
        String body = "{\"date\": \"2027-01-04\", \"area\": \"Faith\", \"text\": \"A made-up day\"}";
        assertEquals(201, send("POST", "/years/2027/entries/journal", body).statusCode());
        assertTrue(send("GET", "/years/2027/entries/journal", null).body().contains("A made-up day"));
    }

    @Test
    void keepsAnsweredPrayers() throws Exception {
        logIn(PASSWORD);
        send("POST", "/years/2027/entries/prayer", "{\"prayer\": \"Made-up prayer\"}");
        assertEquals(204, send("PUT", "/entries/1",
                "{\"prayer\": \"Made-up prayer\", \"answered\": true}").statusCode());
        assertTrue(send("GET", "/years/2027/entries/prayer", null).body().contains("\"answered\":true"));
    }

    @Test
    void savesAJobApplication() throws Exception {
        logIn(PASSWORD);
        String body = "{\"company\": \"Acme\", \"status\": \"Applied\", \"followUp\": \"2027-02-01\"}";
        assertEquals(201, send("POST", "/years/2027/entries/application", body).statusCode());
        assertTrue(send("GET", "/years/2027/entries/application", null).body().contains("Acme"));
    }

    @Test
    void bringsBudgetCategoriesWithoutAmounts() throws Exception {
        logIn(PASSWORD);
        send("POST", "/years/2027/entries/category", "{\"name\": \"Transport\", \"budget\": 800}");
        send("POST", "/years/2027/entries/money", "{\"month\": 1, \"amount\": 150}");
        send("POST", "/years", "{\"year\": 2028, \"from\": 2027, \"categories\": true}");
        String next = send("GET", "/years/2028/entries/category", null).body();
        assertTrue(next.contains("Transport") && !next.contains("800"));
        assertEquals("[]", send("GET", "/years/2028/entries/money", null).body());
        assertEquals(400, send("POST", "/years/2027/entries/money", "{\"amount\": -5}").statusCode());
    }

    @Test
    void savesAWellbeingDay() throws Exception {
        logIn(PASSWORD);
        String body = "{\"date\": \"2027-01-04\", \"mood\": 4, \"sleep\": 7.5}";
        assertEquals(201, send("POST", "/years/2027/entries/wellbeing", body).statusCode());
        assertTrue(send("GET", "/years/2027/entries/wellbeing", null).body().contains("7.5"));
    }

    @Test
    void savesAWeeklyReview() throws Exception {
        logIn(PASSWORD);
        String body = "{\"week\": \"2027-01-04\", \"learned\": \"Start small\"}";
        assertEquals(201, send("POST", "/years/2027/entries/weekly", body).statusCode());
        assertTrue(send("GET", "/years/2027/entries/weekly", null).body().contains("Start small"));
    }

    @Test
    void bringsBackAGoalYouLetGo() throws Exception {
        logIn(PASSWORD);
        send("POST", "/goals", "{\"pillarId\": 1, \"title\": \"Read\"}");
        send("PUT", "/goals/1", "{\"pillarId\": 1, \"title\": \"Read\", \"dropped\": true}");
        assertTrue(send("GET", "/years/2027/goals/let-go", null).body().contains("Read"));
        send("PUT", "/goals/1", "{\"pillarId\": 1, \"month\": 3, \"title\": \"Read more\"}");
        assertTrue(send("GET", "/years/2027/goals", null).body().contains("Read more"));
        assertEquals("[]", send("GET", "/years/2027/goals/let-go", null).body());
    }

    @Test
    void downloadsAWholeYear() throws Exception {
        assertEquals(401, send("GET", "/years/2027/export", null).statusCode());
        logIn(PASSWORD);
        send("POST", "/years/2027/entries/journal", "{\"text\": \"A made-up day\"}");
        String file = send("GET", "/years/2027/export", null).body();
        assertTrue(file.contains("My 2027") && file.contains("A made-up day"));
    }

    @Test
    void changesAndRecoversThePassword() throws Exception {
        assertEquals(401, form("/password", "current=" + PASSWORD + "&password=a-brand-new-one").statusCode());
        logIn(PASSWORD);
        assertEquals(400, form("/password", "current=nope&password=a-brand-new-one").statusCode());
        assertEquals(400, form("/password", "current=" + PASSWORD + "&password=short").statusCode());
        String code = codeIn(form("/password", "current=" + PASSWORD + "&password=a-brand-new-one").body());

        form("/logout", "");
        logIn(PASSWORD);
        assertEquals(401, send("GET", "/years/2027", null).statusCode());

        // The code works once, typed loosely
        String typed = code.replace("-", "").toLowerCase();
        String next = codeIn(form("/recover", "code=" + typed + "&password=another-new-one").body());
        assertEquals(400, form("/recover", "code=" + typed + "&password=third-password").statusCode());
        assertEquals(200, send("GET", "/years/2027", null).statusCode());
        assertTrue(!next.equals(code));
        form("/logout", "");
        logIn("another-new-one");
        assertEquals(200, send("GET", "/years/2027", null).statusCode());
    }

    @Test
    void refusesAnEmptyBody() throws Exception {
        logIn(PASSWORD);
        assertEquals(400, send("POST", "/years/2027/areas", "null").statusCode());
        assertEquals(400, send("POST", "/years/2027/entries/task", "null").statusCode());
        assertEquals(400, send("POST", "/years/2027/entries/task", "").statusCode());
    }

    @Test
    void cannotRecoverWithoutACode() throws Exception {
        assertEquals(400, form("/recover", "code=&password=another-new-one").statusCode());
    }

    @Test
    void googleSignInNeedsMyEmailOrAnInvite() throws Exception {
        assertTrue(send("GET", "/google/status", null).body().contains("false"));
        app.stop();
        String[] email = {"someone.else@example.com"};
        String[] nonce = {""};
        GoogleSignIn google = new GoogleSignIn("my-client", "me@example.com", "https://example.test/",
                (code, redirect) -> {
                    String claims = """
                            {"iss":"https://accounts.google.com","aud":"my-client","exp":4102444800,
                             "nonce":"%s","sub":"1","email":"%s","email_verified":true}""".formatted(nonce[0], email[0]);
                    return "x." + Base64.getUrlEncoder().encodeToString(claims.getBytes()) + ".x";
                });
        app = App.create(dataSource, VAULT, BCrypt.hashpw(PASSWORD, BCrypt.gensalt(4)), google, false).start("localhost", 0);

        assertEquals("/login.html?error=google", location(send("GET", "/google/callback?code=a&state=b", null)));
        for (String who : new String[] {"someone.else@example.com", "me@example.com"}) {
            email[0] = who;
            String google1 = location(send("GET", "/google/login", null));
            nonce[0] = google1.replaceAll(".*[?&]nonce=([^&]+).*", "$1");
            String state = google1.replaceAll(".*[?&]state=([^&]+).*", "$1");
            String end = location(send("GET", "/google/callback?code=a&state=" + state, null));
            boolean mine = who.startsWith("me@");
            assertEquals(mine ? "/" : "/login.html?error=account", end);
            assertEquals(mine ? 200 : 401, send("GET", "/years/2027", null).statusCode());
        }

        // Having just used Google, the old password isn't needed
        assertTrue(send("GET", "/password/status", null).body().contains("false"));
        assertEquals(200, form("/password", "password=set-with-google-1").statusCode());
        // but it is again after an ordinary login
        assertEquals(400, form("/password", "password=set-with-google-2").statusCode());
    }

    @Test
    void wrongGuessesOnlyLockTheOneGuessing() throws Exception {
        for (int i = 0; i < 6; i++) {
            guessFrom("203.0.113.9", "wrong");
        }
        assertEquals("/login.html?error=locked", location(guessFrom("203.0.113.9", PASSWORD)));
        assertEquals("/", location(guessFrom("198.51.100.4", PASSWORD)));
    }

    private HttpResponse<String> guessFrom(String address, String password) throws IOException, InterruptedException {
        return client.send(request("/login")
                .header("X-Forwarded-For", address)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("password=" + password))
                .build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String location(HttpResponse<String> response) {
        return response.headers().firstValue("Location").orElse("");
    }

    private HttpResponse<String> form(String path, String body) throws IOException, InterruptedException {
        return client.send(request(path)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String codeIn(String json) {
        return json.replaceAll(".*\"recoveryCode\":\"([^\"]+)\".*", "$1");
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
