package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.properties.EmergencyAdminProperties;
import io.github.prottayray.guardian.server.properties.SsoProperties;
import io.github.prottayray.guardian.server.repository.AdvisoryLockRepository;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.service.AuditService;
import io.github.prottayray.guardian.server.service.EmergencyAdminService;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import io.github.prottayray.guardian.server.support.PasswordLinkClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

class EmergencyAdminTest extends IntegrationTest {

    private static final String EMAIL = "back@guardian.test";

    @Autowired
    private SsoProperties sso;

    @Autowired
    private AppUserRepository users;

    @Autowired
    private AdvisoryLockRepository locks;

    @Autowired
    private PasswordEncoder passwords;

    @Autowired
    private AuditService audit;

    @Autowired
    private TransactionTemplate transactions;

    @Test
    void whenAddressIsNew_thenEmergencyAccountCanSignIn() {
        start(EMAIL, PASSWORD);

        assertThat(signIn(EMAIL).get("/api/v1/auth/me").json().path("emergency").asBoolean())
                .isTrue();
        assertThat(jdbc.sql("select action || ' ' || system_part from audit_event where id = 1")
                        .query(String.class)
                        .single())
                .isEqualTo("USER_CREATED SERVER_START");
    }

    @Test
    void whenServerStartsAgain_thenThePasswordOfTheAccountStays() {
        start(EMAIL, PASSWORD);

        start(EMAIL.toUpperCase(), "another-long-password");

        assertThat(signIn(EMAIL).get("/api/v1/auth/me").status()).isEqualTo(200);
    }

    @Test
    void whenPasswordIsShort_thenServerDoesNotStart() {
        assertThatThrownBy(() -> start(EMAIL, "short")).hasMessageContaining("GUARDIAN_EMERGENCY_ADMIN_PASSWORD");
    }

    @Test
    void whenSingleSignOnIsTurnedOff_thenPasswordLinkBringsAccountBack() {
        long id = createUser("asha@guardian.test", "MEMBER");
        jdbc.sql("update app_user set password_hash = null, issuer = 'https://id.test', subject = 'a' where id = ?")
                .param(id)
                .update();
        ApiClient admin = signedInAs("ADMIN");

        PasswordLinkClient link = PasswordLinkClient.of(
                anonymous(),
                admin.post("/api/v1/users/" + id + "/password-link", null).json());

        assertThat(link.setPassword().status()).isEqualTo(204);
        assertThat(anonymous()
                        .login("asha@guardian.test", PasswordLinkClient.NEW_PASSWORD)
                        .status())
                .isEqualTo(204);
        assertThat(admin.get("/api/v1/users/" + id).json().path("linked").asBoolean())
                .isFalse();
    }

    private void start(String email, String password) {
        EmergencyAdminService service = new EmergencyAdminService(
                new EmergencyAdminProperties(email, password), sso, users, locks, passwords, audit);
        transactions.executeWithoutResult(status -> service.run(new DefaultApplicationArguments()));
    }
}
