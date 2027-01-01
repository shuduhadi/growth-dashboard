package dev.shudu.growth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.javalin.http.Context;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.stream.Collectors;

// "Sign in with Google". Off unless it is set up in .env.
// One email address belongs to the person who runs the app. Anyone else needs an invite link the first time.
public class GoogleSignIn {

    // Swaps the code Google sends back for an ID token. Tests use a pretend one.
    interface TokenExchange {
        String idToken(String code, String redirectUri) throws IOException, InterruptedException;
    }

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final ObjectMapper JSON = new ObjectMapper();

    private final String clientId;
    private final String ownerEmail;
    private final String redirectUri;
    private final TokenExchange exchange;

    GoogleSignIn(String clientId, String ownerEmail, String appUrl, TokenExchange exchange) {
        this.clientId = clientId;
        this.ownerEmail = ownerEmail;
        this.redirectUri = appUrl.replaceAll("/+$", "") + "/google/callback";
        this.exchange = exchange;
    }

    // null when any of the four settings is missing
    static GoogleSignIn fromEnv(Map<String, String> env) {
        String id = env.get("GOOGLE_CLIENT_ID");
        String secret = env.get("GOOGLE_CLIENT_SECRET");
        String email = env.get("GOOGLE_ALLOWED_EMAIL");
        String url = env.get("APP_URL");
        for (String value : new String[] {id, secret, email, url}) {
            if (value == null || value.isBlank()) {
                return null;
            }
        }
        return new GoogleSignIn(id, email, url, (code, redirect) -> askGoogle(id, secret, code, redirect));
    }

    // Sends the browser to Google, remembering two random values to check on the way back
    void start(Context ctx) {
        // Joining needs a yes to the privacy page first. Someone who already has an account just signs in.
        String invite = ctx.queryParam("invite");
        if (invite != null && !"yes".equals(ctx.queryParam("agree"))) {
            ctx.redirect("/join.html?code=" + URLEncoder.encode(invite, StandardCharsets.UTF_8));
            return;
        }
        String state = random();
        String nonce = random();
        // Anyone can reach this page, so don't keep their session for long
        if (ctx.sessionAttribute("person") == null) {
            ctx.req().getSession().setMaxInactiveInterval(10 * 60);
        }
        ctx.sessionAttribute("googleReset", ctx.queryParam("reset") != null);
        ctx.sessionAttribute("googleInvite", invite);
        ctx.sessionAttribute("googleState", state);
        ctx.sessionAttribute("googleNonce", nonce);
        ctx.redirect("https://accounts.google.com/o/oauth2/v2/auth?" + form(Map.of(
                "client_id", clientId,
                "redirect_uri", redirectUri,
                "response_type", "code",
                "scope", "openid email",
                "state", state,
                "nonce", nonce,
                "prompt", "select_account")));
    }

    void finish(Context ctx, Auth auth) throws SQLException, IOException, InterruptedException {
        String state = ctx.sessionAttribute("googleState");
        String nonce = ctx.sessionAttribute("googleNonce");
        ctx.sessionAttribute("googleState", null); // each attempt works once
        String code = ctx.queryParam("code");

        if (state == null || code == null || !state.equals(ctx.queryParam("state"))) {
            ctx.redirect("/login.html?error=google");
            return;
        }
        JsonNode who = claims(exchange.idToken(code, redirectUri), nonce);
        String invite = ctx.sessionAttribute("googleInvite");
        ctx.sessionAttribute("googleInvite", null);

        if (who == null) {
            ctx.redirect("/login.html?error=google");
        } else if (who.path("email").asText().equalsIgnoreCase(ownerEmail)) {
            auth.signIn(ctx);
            ctx.redirect(Boolean.TRUE.equals(ctx.sessionAttribute("googleReset")) ? "/account.html" : "/");
        } else if (auth.signInGuest(ctx, who.path("sub").asText(), who.path("email").asText(), invite)) {
            ctx.redirect("/");
        } else {
            ctx.redirect("/login.html?error=" + (invite == null ? "account" : "invite"));
        }
    }

    // What Google says about the person, or null if any of it doesn't add up.
    // The token comes straight from Google over HTTPS, in answer to our secret,
    // so its claims are checked here but not its signature
    private JsonNode claims(String idToken, String nonce) throws IOException {
        if (idToken == null) {
            return null;
        }
        String[] parts = idToken.split("\\.");
        if (parts.length != 3) {
            return null;
        }
        JsonNode claims = JSON.readTree(Base64.getUrlDecoder().decode(parts[1]));
        String issuer = claims.path("iss").asText();
        boolean fine = (issuer.equals("https://accounts.google.com") || issuer.equals("accounts.google.com"))
                && claims.path("aud").asText().equals(clientId)
                && claims.path("exp").asLong() > Instant.now().getEpochSecond()
                && claims.path("nonce").asText().equals(nonce)
                && claims.path("email_verified").asBoolean()
                && !claims.path("email").asText().isBlank()
                && !claims.path("sub").asText().isBlank();
        return fine ? claims : null;
    }

    private static String askGoogle(String id, String secret, String code, String redirect)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://oauth2.googleapis.com/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form(Map.of(
                        "code", code,
                        "client_id", id,
                        "client_secret", secret,
                        "redirect_uri", redirect,
                        "grant_type", "authorization_code"))))
                .build();
        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofString());
        return response.statusCode() == 200 ? JSON.readTree(response.body()).path("id_token").asText(null) : null;
    }

    private static String form(Map<String, String> fields) {
        return fields.entrySet().stream()
                .map(f -> f.getKey() + "=" + URLEncoder.encode(f.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }

    private static String random() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
