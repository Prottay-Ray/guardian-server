package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetup;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import io.github.prottayray.guardian.server.support.PasswordLinkClient;
import io.github.prottayray.guardian.server.util.Hashing;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.TestSocketUtils;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.databind.JsonNode;

@ExtendWith(OutputCaptureExtension.class)
class PasswordEmailTest extends IntegrationTest {

    private static final String FORGOT_PASSWORD = "/api/v1/auth/forgot-password";
    private static final int DELIVERY_TIMEOUT_MS = 10_000;
    private static final GreenMail MAIL_SERVER = new GreenMail(
            new ServerSetup(TestSocketUtils.findAvailableTcpPort(), "localhost", ServerSetup.PROTOCOL_SMTP));

    private ApiClient admin;

    @DynamicPropertySource
    static void enableEmail(DynamicPropertyRegistry registry) {
        registry.add("guardian.smtp.enabled", () -> true);
        registry.add("guardian.smtp.host", () -> "localhost");
        registry.add(
                "guardian.smtp.port",
                () -> MAIL_SERVER.getSmtp().getServerSetup().getPort());
        registry.add("guardian.smtp.encryption", () -> "NONE");
        registry.add("guardian.smtp.from-address", () -> "guardian@guardian.test");
    }

    @BeforeEach
    void startMailServer() {
        MAIL_SERVER.reset();
        admin = signedInAs("ADMIN");
    }

    @AfterAll
    static void stopMailServer() {
        MAIL_SERVER.stop();
    }

    @Test
    void whenUserIsAdded_thenOnlyTheyReceiveLinkAndCode() throws Exception {
        JsonNode link = invite("Asha").json().path("passwordLink");

        assertThat(link.path("delivery").asString()).isEqualTo("EMAILED");
        assertThat(link.path("url").isNull()).isTrue();
        MimeMessage email = onlyEmail();
        assertThat(email.getSubject()).isEqualTo("Set up your Guardian account");
        assertThat(email.getAllRecipients()[0]).hasToString("asha@guardian.test");
        assertThat(textOf(email)).contains("An administrator created", "for 24 hours");
        assertThat(linkIn(email).setPassword().status()).isEqualTo(204);
        assertThat(anonymous()
                        .login("asha@guardian.test", PasswordLinkClient.NEW_PASSWORD)
                        .status())
                .isEqualTo(204);
    }

    @Test
    void whenCodeIsWrong_thenPasswordIsNotSetAndLinkStaysUsable() throws Exception {
        invite("Asha");
        PasswordLinkClient link = linkIn(onlyEmail());

        assertThat(link.check().path("codeRequired").asBoolean()).isTrue();
        assertThat(link.setPassword(link.wrongCode()).code()).isEqualTo("INVALID_PASSWORD_CODE");
        assertThat(link.setPassword(null).code()).isEqualTo("INVALID_PASSWORD_CODE");
        assertThat(link.setPassword("12ab56").code()).isEqualTo("INVALID_REQUEST");
        assertThat(anonymous()
                        .login("asha@guardian.test", PasswordLinkClient.NEW_PASSWORD)
                        .status())
                .isEqualTo(401);
        assertThat(link.setPassword().status()).isEqualTo(204);
    }

    @Test
    void whenCodeIsWrongTooOften_thenLinkIsRevoked() throws Exception {
        invite("Asha");
        PasswordLinkClient link = linkIn(onlyEmail());

        List<CompletableFuture<String>> guesses = IntStream.range(0, 5)
                .mapToObj(guess -> CompletableFuture.supplyAsync(
                        () -> link.setPassword(link.wrongCode()).code()))
                .toList();

        assertThat(guesses.stream().map(CompletableFuture::join))
                .containsExactlyInAnyOrder(
                        "INVALID_PASSWORD_CODE",
                        "INVALID_PASSWORD_CODE",
                        "INVALID_PASSWORD_CODE",
                        "INVALID_PASSWORD_CODE",
                        "INVALID_PASSWORD_TOKEN");
        assertThat(link.setPassword().code()).isEqualTo("INVALID_PASSWORD_TOKEN");
        assertThat(link.isUsable()).isFalse();
    }

    @Test
    void whenAdministratorSendsResetLink_thenUserReceivesIt() throws Exception {
        long userId = createUser("asha@guardian.test", "MEMBER");

        ApiClient.Response sent = admin.post("/api/v1/users/" + userId + "/password-link", null);

        assertThat(sent.json().path("delivery").asString()).isEqualTo("EMAILED");
        assertThat(onlyEmail().getSubject()).isEqualTo("Reset your Guardian password");
        assertThat(textOf(onlyEmail())).contains("A new password was requested", "for 30 minutes");
    }

    @Test
    void whenPasswordIsForgotten_thenAuditLogNamesTheAddressOfTheRequest() throws Exception {
        long userId = createUser("asha@guardian.test", "MEMBER");
        forgot("asha@guardian.test");
        onlyEmail();

        JsonNode events = admin.get("/api/v1/audit-events?action=PASSWORD_LINK_REQUESTED")
                .json()
                .path("items");
        assertThat(events.size()).isEqualTo(1);
        assertThat(events.get(0).path("actorType").asString()).isEqualTo("UNKNOWN");
        assertThat(events.get(0).path("affectedUserId").asLong()).isEqualTo(userId);
        assertThat(events.get(0).path("address").asString()).isEqualTo("127.0.0.1");
        assertThat(events.get(0).path("requestId").asString()).isNotBlank();
    }

    @Test
    void whenPasswordIsForgotten_thenUserSetsNewOne() throws Exception {
        createUser("asha@guardian.test", "MEMBER");
        ApiClient session = signIn("asha@guardian.test");

        assertThat(anonymous()
                        .get("/api/v1/auth/options")
                        .json()
                        .path("emailEnabled")
                        .asBoolean())
                .isTrue();
        assertThat(forgot("Asha@guardian.test").status()).isEqualTo(202);

        PasswordLinkClient link = linkIn(onlyEmail());
        assertThat(link.setPassword(link.wrongCode()).code()).isEqualTo("INVALID_PASSWORD_CODE");
        assertThat(session.get("/api/v1/auth/me").status()).isEqualTo(200);
        assertThat(link.setPassword().status()).isEqualTo(204);
        assertThat(session.get("/api/v1/auth/me").status()).isEqualTo(401);
    }

    @Test
    void whenInvitedUserAsksForLink_thenItIsShortAndTheInvitationStays() throws Exception {
        invite("Asha");
        PasswordLinkClient invitation = linkIn(onlyEmail());

        forgot("asha@guardian.test");

        MimeMessage email = lastEmailOf(2);
        assertThat(textOf(email)).contains("for 30 minutes");
        PasswordLinkClient requested = linkIn(email);
        assertThat(requested.isUsable()).isTrue();
        assertThat(invitation.isUsable()).isTrue();

        expire(requested);
        assertThat(requested.isUsable()).isFalse();
        assertThat(requested.setPassword().code()).isEqualTo("INVALID_PASSWORD_TOKEN");
        assertThat(invitation.setPassword().status()).isEqualTo(204);
    }

    @Test
    void whenSomeoneElseAsksForLink_thenThePendingOneStillWorks() throws Exception {
        createUser("asha@guardian.test", "MEMBER");
        forgot("asha@guardian.test");
        PasswordLinkClient first = linkIn(onlyEmail());

        forgot("asha@guardian.test");
        PasswordLinkClient second = linkIn(lastEmailOf(2));

        assertThat(second.setPassword(second.wrongCode()).code()).isEqualTo("INVALID_PASSWORD_CODE");
        assertThat(first.setPassword().status()).isEqualTo(204);
        assertThat(second.isUsable()).isFalse();
        assertThat(second.setPassword().code()).isEqualTo("INVALID_PASSWORD_TOKEN");
    }

    @Test
    void whenLinkIsAdded_thenExpiredOnesAreRemoved() throws Exception {
        createUser("asha@guardian.test", "MEMBER");
        forgot("asha@guardian.test");
        PasswordLinkClient expired = linkIn(onlyEmail());
        forgot("asha@guardian.test");
        PasswordLinkClient valid = linkIn(lastEmailOf(2));
        expire(expired);

        forgot("asha@guardian.test");
        PasswordLinkClient added = linkIn(lastEmailOf(3));

        assertThat(redis.opsForHash().keys("AUTH:PASSWORD_LINKS:" + added.userId()))
                .containsExactlyInAnyOrder(Hashing.sha256Hex(valid.token()), Hashing.sha256Hex(added.token()));
    }

    @Test
    void whenAdministratorSendsLink_thenEarlierOnesEnd() throws Exception {
        long userId = createUser("asha@guardian.test", "MEMBER");
        forgot("asha@guardian.test");
        PasswordLinkClient requested = linkIn(onlyEmail());

        admin.post("/api/v1/users/" + userId + "/password-link", null);

        assertThat(requested.isUsable()).isFalse();
        assertThat(linkIn(lastEmailOf(2)).setPassword().status()).isEqualTo(204);
    }

    @Test
    void whenAddressWasCorrected_thenNewLinkGoesToTheNewOne() throws Exception {
        long userId = createUser("ahsa@guardian.test", "MEMBER");
        admin.patch("/api/v1/users/" + userId, Map.of("email", "asha@guardian.test"));

        forgot("ahsa@guardian.test");
        admin.post("/api/v1/users/" + userId + "/password-link", null);

        assertThat(onlyEmail().getAllRecipients()[0]).hasToString("asha@guardian.test");
        assertThat(linkIn(onlyEmail()).setPassword().status()).isEqualTo(204);
    }

    @Test
    void whenAccountIsUnknownOrInactive_thenAnswerIsTheSameAndNothingIsSent() throws Exception {
        long left = createUser("left@guardian.test", "MEMBER");
        admin.patch("/api/v1/users/" + left, Map.of("status", "INACTIVE"));
        createUser("asha@guardian.test", "MEMBER");

        ApiClient.Response unknown = forgot("nobody@guardian.test");
        ApiClient.Response inactive = forgot("left@guardian.test");
        ApiClient.Response known = forgot("asha@guardian.test");

        assertThat(unknown.status()).isEqualTo(inactive.status()).isEqualTo(known.status());
        assertThat(unknown.json()).isEqualTo(inactive.json()).isEqualTo(known.json());
        assertThat(onlyEmail().getAllRecipients()[0]).hasToString("asha@guardian.test");
    }

    @Test
    void whenSameAddressIsRequestedTooOften_thenItIsThrottled() {
        for (int attempt = 0; attempt < 3; attempt++) {
            assertThat(forgot("nobody@guardian.test").status()).isEqualTo(202);
        }

        assertThat(forgot("NOBODY@guardian.test").code()).isEqualTo("RATE_LIMITED");
        assertThat(forgot("someone-else@guardian.test").status()).isEqualTo(202);
    }

    @Test
    void whenMailServerIsDown_thenAdministratorReceivesLinkWithoutCode(CapturedOutput output) {
        MAIL_SERVER.stop();

        ApiClient.Response created = invite("Asha");

        JsonNode link = created.json().path("passwordLink");
        assertThat(created.status()).isEqualTo(201);
        assertThat(link.path("delivery").asString()).isEqualTo("EMAIL_FAILED");
        assertThat(PasswordLinkClient.of(anonymous(), link).setPassword().status())
                .isEqualTo(204);
        assertThat(output).contains("Could not send an email through localhost").doesNotContain("asha@guardian.test");
        assertThat(anonymous().get("/actuator/health").status()).isEqualTo(200);
    }

    @Test
    void whenNameContainsMarkup_thenItIsShownAsText() throws Exception {
        String name = "<img src=x> & \"Asha\"";
        invite(name);

        assertThat(GreenMailUtil.getWholeMessage(onlyEmail())).contains("cid:logo", "Content-ID: <logo>");
        assertThat(htmlOf(onlyEmail())).contains(HtmlUtils.htmlEscape(name)).doesNotContain("<img src=x>");
        assertThat(textOf(onlyEmail())).contains("Hello " + name);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Asha\r\n\r\nYour account is locked. Call 0800 123 456",
                "https://evil.test/sign-in",
                "Asha evil.test",
                "evil。test",
                "asha@evil.test"
            })
    void whenNameWouldPutLinkOrNumberIntoTheEmail_thenItIsLeftOut(String name) throws Exception {
        invite(name);

        assertThat(htmlOf(onlyEmail())).contains(">Hello,</p>").doesNotContain("evil", "locked");
        assertThat(textOf(onlyEmail())).startsWith("Hello,").doesNotContain("evil", "locked");
    }

    @Test
    void whenNameHasSeveralLines_thenItIsWrittenInOne() throws Exception {
        invite("Asha\r\n\u202E\tRao");

        assertThat(textOf(onlyEmail())).startsWith("Hello Asha Rao,");
    }

    @Test
    void whenEmailIsSent_thenItDoesNotNameTheComputerOfTheServer() throws Exception {
        invite("Asha");

        assertThat(onlyEmail().getMessageID()).endsWith("@guardian.test>");
        assertThat(onlyEmail().getHeader("X-Auto-Response-Suppress")).containsExactly("All");
    }

    @Test
    void whenAuthenticationIsNotRecent_thenAddingUserRequiresReauthentication() {
        forgetPasswordConfirmations();

        assertThat(invite("Asha").code()).isEqualTo("REAUTHENTICATION_REQUIRED");
        assertThat(jdbc.sql("select count(*) from app_user").query(Long.class).single())
                .isEqualTo(1);
    }

    @Test
    void whenEmailIsSentInBackground_thenLogNamesRequestButNoSecrets(CapturedOutput output) throws Exception {
        createUser("asha@guardian.test", "MEMBER");
        String requestId = forgot("asha@guardian.test")
                .headers()
                .firstValue("X-Request-ID")
                .orElseThrow();

        PasswordLinkClient link = linkIn(onlyEmail());

        assertThat(output.getAll().lines().filter(line -> line.contains("Issued RESET link")))
                .singleElement()
                .asString()
                .contains(requestId);
        assertThat(output).doesNotContain("asha@guardian.test", link.token(), " " + link.code());
    }

    private ApiClient.Response invite(String name) {
        return admin.post(
                "/api/v1/users", Map.of("email", "asha@guardian.test", "displayName", name, "role", "MEMBER"));
    }

    private ApiClient.Response forgot(String email) {
        return anonymous().post(FORGOT_PASSWORD, Map.of("email", email));
    }

    private static MimeMessage onlyEmail() {
        assertThat(MAIL_SERVER.waitForIncomingEmail(DELIVERY_TIMEOUT_MS, 1)).isTrue();
        assertThat(MAIL_SERVER.getReceivedMessages()).hasSize(1);
        return MAIL_SERVER.getReceivedMessages()[0];
    }

    private static MimeMessage lastEmailOf(int count) {
        assertThat(MAIL_SERVER.waitForIncomingEmail(DELIVERY_TIMEOUT_MS, count)).isTrue();
        return MAIL_SERVER.getReceivedMessages()[count - 1];
    }

    // Only this link is over. The others of the user stay in the same hash.
    private void expire(PasswordLinkClient link) {
        String key = "AUTH:PASSWORD_LINKS:" + link.userId();
        String field = Hashing.sha256Hex(link.token());
        String stored = redis.<String, String>opsForHash().get(key, field);
        redis.opsForHash().put(key, field, stored.replaceAll("\"expiresAtMs\":[0-9]+", "\"expiresAtMs\":1"));
    }

    private PasswordLinkClient linkIn(MimeMessage email) throws Exception {
        String text = textOf(email);
        return PasswordLinkClient.of(
                anonymous(), find("https://console\\.test/set-password#\\S+", text), find("(?<=code: )[0-9]{6}", text));
    }

    private static String find(String pattern, String text) {
        Matcher matcher = Pattern.compile(pattern).matcher(text);
        assertThat(matcher.find()).as(pattern).isTrue();
        return matcher.group();
    }

    private static String textOf(MimeMessage email) throws Exception {
        return part(email, 0);
    }

    private static String htmlOf(MimeMessage email) throws Exception {
        return part(email, 1);
    }

    private static String part(MimeMessage email, int index) throws MessagingException, IOException {
        MimeMultipart related = (MimeMultipart) email.getContent();
        MimeMultipart alternatives = (MimeMultipart) related.getBodyPart(0).getContent();
        return alternatives.getBodyPart(index).getContent().toString();
    }
}
