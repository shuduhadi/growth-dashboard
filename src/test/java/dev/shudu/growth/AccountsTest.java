package dev.shudu.growth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.javalin.Javalin;
import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mindrot.jbcrypt.BCrypt;
import org.postgresql.ds.PGSimpleDataSource;

// Several people using the same app: who gets in, and that nobody reaches anyone else's data
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class AccountsTest {

    private static final String PASSWORD = "a-test-password";
    private static final Vault VAULT = new Vault("dGVzdC1vbmx5LXRlc3Qtb25seS10ZXN0LW9ubHktMTI=");
    private static final String EMPTY_YEAR = """
            {"year":2027,"from":null,"words":false,"areas":false,"goals":false,
             "schedule":false,"habits":false,"categories":false}""";

    private PGSimpleDataSource dataSource;
    private Javalin app;
    private String googleAccount; // who the pretend Google says is signing in
    private String nonce;

    @BeforeEach
    void start() throws Exception {
        String url = System.getenv("TEST_DB_URL");
        assertTrue(url.split("[?]")[0].endsWith("_test"), "TEST_DB_URL must end in _test");
        dataSource = new PGSimpleDataSource();
        dataSource.setUrl(url);
        dataSource.setUser(System.getenv("DB_USER"));
        dataSource.setPassword(System.getenv("DB_PASSWORD"));
        clean(null);

        GoogleSignIn google = new GoogleSignIn("my-client", "owner@example.com", "https://example.test/",
                (code, redirect) -> {
                    String claims = """
                            {"iss":"https://accounts.google.com","aud":"my-client","exp":4102444800,"nonce":"%s",
                             "sub":"google-%s","email":"%s@example.com","email_verified":true}"""
                            .formatted(nonce, googleAccount, googleAccount);
                    return "x." + Base64.getUrlEncoder().encodeToString(claims.getBytes()) + ".x";
                });
        app = App.create(dataSource, VAULT, BCrypt.hashpw(PASSWORD, BCrypt.gensalt(4)), google, false).start("localhost", 0);
    }

    @AfterEach
    void stop() {
        app.stop();
    }

    @Test
    void peopleNeedTheCurrentInviteLinkOnlyOnce() throws Exception {
        Visitor owner = owner();
        assertEquals("/login.html?error=account", new Visitor().google("thandi", null));
        assertEquals("/login.html?error=invite", new Visitor().google("thandi", "made-up"));

        String code = invite(owner);
        HttpResponse<String> withoutAgreeing = new Visitor().send("GET", "/google/login?invite=" + code, null);
        assertEquals("/join.html?code=" + code, withoutAgreeing.headers().firstValue("Location").orElse(""));
        Visitor thandi = new Visitor();
        assertEquals("/", thandi.google("thandi", code));
        assertEquals(200, thandi.status("GET", "/years", null));

        String newer = invite(owner);
        assertEquals("/login.html?error=invite", new Visitor().google("sipho", code));
        assertEquals("/", new Visitor().google("sipho", newer));
        assertEquals(204, owner.status("DELETE", "/invite", null));
        assertEquals("/login.html?error=invite", new Visitor().google("lebo", newer));
        // Someone who already joined just signs in
        assertEquals("/", new Visitor().google("thandi", null));
    }

    @Test
    void nobodyCanSeeOrChangeAnotherPersonsData() throws Exception {
        Visitor owner = owner();
        fill(owner, "ownersecret");
        String before = owner.send("GET", "/export", null).body();
        assertTrue(before.contains("ownersecret"));

        Visitor guest = guest(owner, "thandi");
        // Before the guest has anything, every page they can read is empty
        for (String path : List.of("/years/2027", "/years/2027/export", "/check-ins/2027-01-05")) {
            assertEquals(404, guest.status("GET", path, null), path);
        }
        fill(guest, "guestsecret");
        for (String path : List.of("/export", "/years", "/years/2027", "/years/2027/pillars", "/years/2027/goals",
                "/years/2027/goals/let-go", "/years/2027/scores", "/reflections/2027/1", "/years/2027/entries/journal",
                "/check-ins?from=2000-01-01&to=2100-01-01", "/check-ins/2027-01-05", "/streak?today=2027-01-05",
                "/time?from=2000-01-01&to=2100-12-31", "/profile", "/reminder", "/me")) {
            HttpResponse<String> response = guest.send("GET", path, null);
            assertEquals(200, response.statusCode(), path);
            assertFalse(response.body().contains("ownersecret"), path);
            assertFalse(response.body().contains("\"minutes\":60"), path); // both filled in 30
        }

        // The ids of what belongs to the owner
        int area = number("SELECT p.id FROM pillars p JOIN years y ON y.id = p.year_id WHERE y.user_id = 1");
        int mine = number("SELECT p.id FROM pillars p JOIN years y ON y.id = p.year_id WHERE y.user_id = 2");
        int goal = number("SELECT min(id) FROM goals WHERE pillar_id = " + area);
        int myGoal = number("SELECT min(id) FROM goals WHERE pillar_id = " + mine);
        int entry = number("SELECT e.id FROM entries e JOIN years y ON y.id = e.year_id WHERE y.user_id = 1");
        String title = "\"title\":\"mischief\",\"month\":1,\"done\":true,\"dropped\":true";

        String[][] refused = {
                {"PUT", "/areas/" + area, "{\"name\":\"mischief\"}"},
                {"DELETE", "/areas/" + area, null},
                {"POST", "/goals", "{\"pillarId\":" + area + "," + title + "}"},
                {"PUT", "/goals/" + goal, "{\"pillarId\":" + area + "," + title + "}"},
                {"PUT", "/goals/" + goal, "{\"pillarId\":" + mine + "," + title + "}"},
                {"PUT", "/goals/" + myGoal, "{\"pillarId\":" + area + "," + title + "}"},
                {"POST", "/goals/" + goal + "/carry", "{\"pillarId\":" + mine + ",\"month\":1}"},
                {"POST", "/goals/" + myGoal + "/carry", "{\"pillarId\":" + area + ",\"month\":1}"},
                {"PUT", "/entries/" + entry, "{\"text\":\"mischief\"}"},
                {"PUT", "/reflections/2027/1", "{\"scores\":{\"" + area + "\":1}}"},
                {"PUT", "/check-ins/2027-01-05",
                        "{\"devotional\":false,\"pillarId\":" + area + ",\"minutes\":1,\"note\":\"mischief\"}"},
        };
        for (String[] call : refused) {
            int status = guest.status(call[0], call[1], call[2]);
            assertTrue(status == 400 || status == 404, call[0] + " " + call[1] + " gave " + status);
        }
        // These answer politely, but must change nothing
        guest.send("DELETE", "/entries/" + entry, null);
        guest.send("PUT", "/years/2027/areas/order", "{\"ids\":[" + mine + "," + area + "]}");
        guest.send("PUT", "/years/2027/entries/journal/order", "{\"ids\":[999," + entry + "]}");
        guest.send("PUT", "/profile/colours", "{\"colours\":\"ocean\"}");
        guest.send("POST", "/years", EMPTY_YEAR.replace("2027,\"from\":null", "2028,\"from\":2027").replace("false", "true"));

        assertEquals(before, owner.send("GET", "/export", null).body());
        assertFalse(guest.send("GET", "/export", null).body().contains("ownersecret"));
    }

    @Test
    void onlyThePersonWhoRunsTheAppManagesPeople() throws Exception {
        Visitor owner = owner();
        Visitor guest = guest(owner, "thandi");
        for (String[] call : new String[][] {{"GET", "/people"}, {"GET", "/people/"}, {"DELETE", "/people/1"},
                {"GET", "/invite"}, {"POST", "/invite"}, {"DELETE", "/invite"}, {"POST", "/password"}}) {
            assertEquals(403, guest.status(call[0], call[1], null), call[1]);
            assertEquals(401, new Visitor().status(call[0], call[1], null), call[1]);
        }
        assertTrue(owner.send("GET", "/people", null).body().contains("thandi@example.com"));
        assertEquals(404, owner.status("DELETE", "/people/1", null));
        assertEquals(204, owner.status("DELETE", "/people/2", null));
        assertEquals(401, guest.status("GET", "/years", null));
    }

    @Test
    void deletingAnAccountLeavesNothingBehind() throws Exception {
        Visitor owner = owner();
        fill(owner, "ownersecret");
        String before = owner.send("GET", "/export", null).body();
        long rows = allRows();

        Visitor guest = guest(owner, "thandi");
        fill(guest, "guestsecret");
        Visitor otherDevice = new Visitor();
        otherDevice.google("thandi", null);

        assertEquals(204, guest.status("DELETE", "/me", null));
        assertEquals(401, guest.status("GET", "/years", null));
        assertEquals(401, otherDevice.status("GET", "/years", null));
        assertEquals(before, owner.send("GET", "/export", null).body());
        assertEquals(rows + 1, allRows()); // the invite link is the only row more
        assertEquals(409, owner.status("DELETE", "/me", null));
    }

    @Test
    void remindsOnlyPeopleWhoAskedAndHaveNotCheckedIn() throws Exception {
        Visitor owner = owner();
        ReminderRepository.addFromEnv(dataSource, "from-env", java.time.LocalTime.of(20, 0));
        Visitor guest = guest(owner, "thandi");
        assertEquals(400, guest.status("PUT", "/reminder", "{\"at\":\"late\"}"));
        assertTrue(guest.send("PUT", "/reminder", "{\"at\":\"23:30\"}").body().contains("bloom365-"));

        assertEquals(List.of(), dueAt("2027-01-05T19:59"));
        assertEquals(List.of(1), dueAt("2027-01-05T20:01"));
        assertEquals(List.of(), dueAt("2027-01-05T21:30"));
        assertEquals(List.of(2), dueAt("2027-01-05T23:30"));

        ReminderRepository.markSent(dataSource, 2, java.time.LocalDate.of(2027, 1, 5));
        assertEquals(List.of(), dueAt("2027-01-05T23:31"));
        assertEquals(List.of(2), dueAt("2027-01-06T23:31"));
        // A check-in by one person doesn't silence the other's reminder
        guest.send("PUT", "/check-ins/2027-01-06", "{\"devotional\":true,\"pillarId\":null,\"minutes\":0,\"note\":null}");
        assertEquals(List.of(), dueAt("2027-01-06T23:31"));
        assertEquals(List.of(1), dueAt("2027-01-06T20:31"));

        // Turned off in the app stays off, even though .env still has it
        owner.send("DELETE", "/reminder", null);
        ReminderRepository.addFromEnv(dataSource, "from-env", java.time.LocalTime.of(20, 0));
        assertEquals(List.of(), dueAt("2027-01-07T20:01"));
    }

    @Test
    void whatWasSavedBeforeAccountsStaysWithTheOwner() throws Exception {
        clean("8");
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO years (year, title) VALUES (2027, 'My 2027')");
            statement.execute("INSERT INTO areas (name) VALUES ('Faith')");
            statement.execute("INSERT INTO pillars (year_id, area_id, name, position) VALUES (1, 1, 'Quiet time', 1)");
            statement.execute("INSERT INTO check_ins (check_date, pillar_id, minutes, note) VALUES ('2027-01-01', 1, 20, 'old note')");
            statement.execute("INSERT INTO entries (year_id, kind, data) VALUES (1, 'journal', '{\"text\":\"old entry\"}')");
            statement.execute("INSERT INTO profile (id, name, colours) VALUES (1, 'Old name', 'dusk')");
        }
        Flyway.configure().dataSource(dataSource).load().migrate();
        assertTrue(everythingInTheDatabase().contains("old note"));
        VAULT.prepare(dataSource);
        String after = everythingInTheDatabase();
        for (String saved : List.of("My 2027", "Faith", "Quiet time", "old note", "Old name", "old entry")) {
            assertFalse(after.contains(saved), saved);
        }
        VAULT.prepare(dataSource); // running it again changes nothing
        assertEquals(after, everythingInTheDatabase());

        Visitor owner = owner();
        String mine = owner.send("GET", "/export", null).body();
        for (String saved : List.of("My 2027", "Faith", "old note", "Old name", "dusk", "old entry", "\"minutes\":20")) {
            assertTrue(mine.contains(saved), saved);
        }
        String guests = guest(owner, "thandi").send("GET", "/export", null).body();
        assertTrue(guests.contains("\"years\":{}"));
        assertFalse(guests.contains("Old name"));
    }

    @Test
    void theDatabaseHoldsNothingReadable() throws Exception {
        Visitor owner = owner();
        fill(owner, "ownersecret");
        Visitor guest = guest(owner, "thandi");
        fill(guest, "guestsecret");
        guest.send("POST", "/years", EMPTY_YEAR.replace("2027,\"from\":null", "2028,\"from\":2027").replace("false", "true"));
        assertTrue(guest.send("GET", "/years/2028", null).body().contains("guestsecret"));

        String database = everythingInTheDatabase();
        for (String typed : List.of("ownersecret", "guestsecret", "Faith", "2000-05-17")) {
            assertFalse(database.contains(typed), typed);
        }
    }

    @Test
    void onlyTheRightKeyAndPersonOpenText() throws Exception {
        String locked = VAULT.of(2).lock("hello");
        assertEquals("hello", VAULT.of(2).open(locked));
        assertFalse(locked.equals(VAULT.of(2).lock("hello"))); // the same words never look the same
        assertThrows(IllegalStateException.class, () -> VAULT.of(1).open(locked));

        VAULT.prepare(dataSource);
        Vault wrong = new Vault(Base64.getEncoder().encodeToString(new byte[32]));
        assertThrows(IllegalStateException.class, () -> wrong.prepare(dataSource));
    }

    // ---------- helpers ----------

    // Every row of every table, the way someone looking at the database would see it
    private String everythingInTheDatabase() throws SQLException {
        StringBuilder all = new StringBuilder();
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            for (String table : tables()) {
                try (ResultSet rows = statement.executeQuery("SELECT t::text FROM " + table + " t")) {
                    while (rows.next()) {
                        all.append(rows.getString(1)).append('\n');
                    }
                }
            }
        }
        return all.toString();
    }

    private void clean(String upTo) {
        var flyway = Flyway.configure().dataSource(dataSource).cleanDisabled(false);
        (upTo == null ? flyway : flyway.target(upTo)).load().clean();
        (upTo == null ? flyway : flyway.target(upTo)).load().migrate();
    }

    private Visitor owner() throws Exception {
        Visitor owner = new Visitor();
        assertEquals("/", owner.google("owner", null));
        return owner;
    }

    private Visitor guest(Visitor owner, String name) throws Exception {
        Visitor guest = new Visitor();
        assertEquals("/", guest.google(name, invite(owner)));
        return guest;
    }

    private static String invite(Visitor owner) throws Exception {
        return owner.send("POST", "/invite", null).body().replaceAll(".*\"code\":\"([^\"]+)\".*", "$1");
    }

    // Puts something in every part of the app, with the same year, area and dates for everyone
    private void fill(Visitor who, String word) throws Exception {
        assertEquals(201, who.status("POST", "/years", EMPTY_YEAR));
        assertEquals(201, who.status("POST", "/years/2027/areas", "{\"name\":\"Faith\"}"));
        int area = Integer.parseInt(who.send("GET", "/years/2027/pillars", null).body()
                .replaceAll(".*\"id\":(\\d+).*", "$1"));
        String quarters = String.join(",", Stream.generate(() -> "{\"theme\":\"" + word + "\"}").limit(4).toList());
        String[][] calls = {
                {"PUT", "/years/2027", "{\"title\":\"" + word + "\",\"letter\":\"" + word + "\",\"quarters\":[" + quarters + "]}"},
                {"PUT", "/profile", "{\"name\":\"" + word + "\",\"birthday\":\"2000-05-17\"}"},
                {"POST", "/goals", "{\"pillarId\":" + area + ",\"month\":1,\"title\":\"" + word + "\"}"},
                {"POST", "/goals", "{\"pillarId\":" + area + ",\"month\":null,\"title\":\"" + word + "\"}"},
                {"POST", "/years/2027/entries/journal", "{\"date\":\"2027-01-05\",\"text\":\"" + word + "\"}"},
                {"PUT", "/reflections/2027/1", "{\"proud\":\"" + word + "\",\"scores\":{\"" + area + "\":4}}"},
                {"PUT", "/check-ins/2027-01-05",
                        "{\"devotional\":true,\"pillarId\":" + area + ",\"minutes\":30,\"note\":\"" + word + "\"}"},
                {"PUT", "/reminder", "{\"at\":\"20:00\"}"},
        };
        for (String[] call : calls) {
            int status = who.status(call[0], call[1], call[2]);
            assertTrue(status < 300, call[1] + " gave " + status);
        }
    }

    private int number(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery(sql)) {
            assertTrue(row.next(), sql);
            return row.getInt(1);
        }
    }

    // How many rows there are in the whole database, whatever tables are added later
    private long allRows() throws SQLException {
        long total = 0;
        for (String table : tables()) {
            total += number("SELECT count(*) FROM " + table);
        }
        return total;
    }

    private List<String> tables() throws SQLException {
        List<String> tables = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                     "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'")) {
            while (rows.next()) {
                tables.add(rows.getString(1));
            }
        }
        return tables;
    }

    private List<Integer> dueAt(String time) throws SQLException {
        return ReminderRepository.due(dataSource, LocalDateTime.parse(time)).stream()
                .map(ReminderRepository.Due::userId).sorted().toList();
    }

    // One browser, with its own cookies
    private class Visitor {

        private final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

        // Signs in with Google and returns where the app sends them
        String google(String account, String code) throws IOException, InterruptedException {
            String start = location(send("GET", "/google/login" + (code == null ? "" : "?agree=yes&invite=" + code), null));
            googleAccount = account;
            nonce = start.replaceAll(".*[?&]nonce=([^&]+).*", "$1");
            return location(send("GET",
                    "/google/callback?code=a&state=" + start.replaceAll(".*[?&]state=([^&]+).*", "$1"), null));
        }

        int status(String method, String path, String json) throws IOException, InterruptedException {
            return send(method, path, json).statusCode();
        }

        HttpResponse<String> send(String method, String path, String json) throws IOException, InterruptedException {
            return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + app.port() + path))
                    .header("Content-Type", "application/json")
                    .method(method, json == null
                            ? HttpRequest.BodyPublishers.noBody()
                            : HttpRequest.BodyPublishers.ofString(json))
                    .build(), HttpResponse.BodyHandlers.ofString());
        }

        private String location(HttpResponse<String> response) {
            return response.headers().firstValue("Location").orElse("");
        }
    }
}
