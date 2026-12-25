package io.github.prottayray.guardian.server.support;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// A real Keycloak, with one realm. It keeps running for all tests, so every test uses people of its own.
public final class IdentityProvider {

    public static final String CLIENT_ID = "guardian-server";
    public static final String CLIENT_SECRET = "test-only";
    public static final String ADMIN_GROUP = "guardian-admins";
    public static final String PASSWORD = "password-at-the-provider";

    private static final int PORT = 8080;
    private static final Pattern FORM = Pattern.compile("action=\"([^\"]+)\"");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final GenericContainer<?> KEYCLOAK = new GenericContainer<>("quay.io/keycloak/keycloak:26.8.4")
            .withExposedPorts(PORT)
            .withAccessToHost(true)
            .withCopyFileToContainer(
                    MountableFile.forClasspathResource("keycloak/guardian-realm.json"),
                    "/opt/keycloak/data/import/guardian-realm.json")
            .withCommand("start-dev", "--import-realm")
            .waitingFor(Wait.forHttp("/realms/guardian").forPort(PORT).withStartupTimeout(Duration.ofMinutes(3)));

    private IdentityProvider() {}

    public static synchronized String issuer() {
        if (!KEYCLOAK.isRunning()) {
            KEYCLOAK.start();
        }
        return address() + "/realms/guardian";
    }

    // Returns the ID of the person, which never changes.
    public static String createPerson(String email, boolean verified) {
        HttpResponse<String> created = admin("POST", "/users", personal(email, verified));
        return created.headers().firstValue("Location").orElseThrow().replaceFirst(".*/", "");
    }

    public static void changeEmail(String personId, String email, boolean verified) {
        admin("PUT", "/users/" + personId, personal(email, verified));
    }

    public static void addToAdmins(String personId) {
        admin("PUT", "/users/" + personId + "/groups/" + adminGroupId(), null);
    }

    public static void removeFromAdmins(String personId) {
        admin("DELETE", "/users/" + personId + "/groups/" + adminGroupId(), null);
    }

    public static void signOutEverywhere(String personId) {
        admin("POST", "/users/" + personId + "/logout", null);
    }

    public static void sendSignOutsTo(String url) {
        JsonNode client =
                read(admin("GET", "/clients?clientId=" + CLIENT_ID, null)).get(0);
        Map<String, Object> attributes = new HashMap<>();
        client.path("attributes").properties().forEach(entry -> attributes.put(entry.getKey(), entry.getValue()));
        attributes.put("backchannel.logout.url", url);
        admin(
                "PUT",
                "/clients/" + client.path("id").asString(),
                Map.of("clientId", CLIENT_ID, "attributes", attributes));
    }

    private static Map<String, Object> personal(String email, boolean verified) {
        return Map.of(
                "username",
                email,
                "email",
                email,
                "emailVerified",
                verified,
                "firstName",
                "Asha",
                "lastName",
                "Rao",
                "enabled",
                true,
                "credentials",
                List.of(Map.of("type", "password", "value", PASSWORD, "temporary", false)));
    }

    private static String adminGroupId() {
        return read(admin("GET", "/groups?search=" + ADMIN_GROUP, null))
                .get(0)
                .path("id")
                .asString();
    }

    private static HttpResponse<String> admin(String method, String path, Object body) {
        String form = "grant_type=client_credentials&client_id=test-setup&client_secret=" + CLIENT_SECRET;
        String token = read(send(
                        HttpRequest.newBuilder(URI.create(address() + "/realms/guardian/protocol/openid-connect/token"))
                                .header("Content-Type", "application/x-www-form-urlencoded")
                                .POST(BodyPublishers.ofString(form))))
                .path("access_token")
                .asString();
        HttpResponse<String> response =
                send(HttpRequest.newBuilder(URI.create(address() + "/admin/realms/guardian" + path))
                        .header("Authorization", "Bearer " + token)
                        .header("Content-Type", "application/json")
                        .method(
                                method,
                                body == null
                                        ? BodyPublishers.noBody()
                                        : BodyPublishers.ofString(JSON.writeValueAsString(body))));
        if (response.statusCode() >= 300) {
            throw new IllegalStateException(method + " " + path + ": " + response.statusCode() + " " + response.body());
        }
        return response;
    }

    private static String address() {
        return "http://localhost:" + KEYCLOAK.getMappedPort(PORT);
    }

    private static JsonNode read(HttpResponse<String> response) {
        return JSON.readTree(response.body());
    }

    private static HttpResponse<String> send(HttpRequest.Builder request) {
        try {
            return HTTP.send(request.build(), BodyHandlers.ofString());
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    // What the browser of a person has of the provider. Cookies for HTTPS are sent too, as browsers do for localhost.
    public static final class Browser {

        private final Map<String, String> cookies = new HashMap<>();

        // Follows the way from Guardian to the provider, and returns the address with which it sends the browser back.
        public URI signIn(String authorizationUrl, String email) {
            HttpResponse<String> page = open(HttpRequest.newBuilder(URI.create(authorizationUrl)));
            if (page.statusCode() == 302) {
                return location(page);
            }
            Matcher form = FORM.matcher(page.body());
            if (!form.find()) {
                throw new IllegalStateException("No form: " + page.statusCode() + " " + page.body());
            }
            String fields = "username=" + URLEncoder.encode(email, StandardCharsets.UTF_8) + "&password=" + PASSWORD;
            return location(open(HttpRequest.newBuilder(URI.create(form.group(1).replace("&amp;", "&")))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(BodyPublishers.ofString(fields))));
        }

        public boolean isAskedForPassword(String authorizationUrl) {
            return open(HttpRequest.newBuilder(URI.create(authorizationUrl))).statusCode() == 200;
        }

        private HttpResponse<String> open(HttpRequest.Builder request) {
            if (!cookies.isEmpty()) {
                request.header(
                        "Cookie",
                        cookies.entrySet().stream()
                                .map(cookie -> cookie.getKey() + "=" + cookie.getValue())
                                .collect(Collectors.joining("; ")));
            }
            HttpResponse<String> response = send(request);
            response.headers().allValues("Set-Cookie").forEach(header -> {
                String[] cookie = header.split(";", 2)[0].split("=", 2);
                cookies.put(cookie[0], cookie[1]);
            });
            return response;
        }

        private static URI location(HttpResponse<String> response) {
            return URI.create(response.headers()
                    .firstValue("Location")
                    .orElseThrow(() -> new IllegalStateException("Not sent back: " + response.body())));
        }
    }
}
