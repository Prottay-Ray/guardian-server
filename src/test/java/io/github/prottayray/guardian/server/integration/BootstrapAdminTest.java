package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.properties.BootstrapAdminProperties;
import io.github.prottayray.guardian.server.repository.AdvisoryLockRepository;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.service.AuditService;
import io.github.prottayray.guardian.server.service.BootstrapAdminService;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

class BootstrapAdminTest extends IntegrationTest {

    private static final String EMAIL = "first@guardian.test";

    @Autowired
    private List<ApplicationRunner> runners;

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
    void whenInstallationIsEmpty_thenConfiguredAdministratorCanSignIn() throws IOException {
        start(EMAIL, PASSWORD);

        JsonNode me = signIn(EMAIL).get("/api/v1/auth/me").json();
        assertThat(me.path("role").asString()).isEqualTo("ADMIN");
        assertThat(me.path("displayName").asString()).isEqualTo("Administrator");
        assertThat(jdbc.sql("select action || ' ' || system_part from audit_event where id = 1")
                        .query(String.class)
                        .single())
                .isEqualTo("USER_CREATED SERVER_START");
        assertThat(runners).hasAtLeastOneElementOfType(BootstrapAdminService.class);
    }

    @Test
    void whenServerStartsAgain_thenAdministratorStaysAsItIs() throws IOException {
        start(EMAIL, PASSWORD);
        List<Map<String, Object>> before = accounts();

        start(EMAIL, "another-long-password");
        start("second@guardian.test", "another-long-password");

        assertThat(accounts()).hasSize(1).isEqualTo(before);
        assertThat(signIn(EMAIL).get("/api/v1/auth/me").status()).isEqualTo(200);
    }

    @Test
    void whenSomebodyElseHasAnAccount_thenNoAdministratorIsCreated() throws IOException {
        createUser("member@guardian.test", "MEMBER");

        start(EMAIL, PASSWORD);

        assertThat(accounts()).hasSize(1);
    }

    @Test
    void whenPasswordIsShort_thenServerDoesNotStart() {
        assertThatThrownBy(() -> start(EMAIL, "short")).hasMessageContaining("GUARDIAN_BOOTSTRAP_ADMIN_PASSWORD");
        assertThat(accounts()).isEmpty();
    }

    private List<Map<String, Object>> accounts() {
        return jdbc.sql("select * from app_user").query().listOfRows();
    }

    // As at the start of a server with these variables.
    private void start(String email, String password) throws IOException {
        StandardEnvironment environment = new StandardEnvironment();
        environment
                .getPropertySources()
                .addFirst(new MapPropertySource(
                        "variables",
                        Map.of(
                                "GUARDIAN_BOOTSTRAP_ADMIN_EMAIL",
                                email,
                                "GUARDIAN_BOOTSTRAP_ADMIN_PASSWORD",
                                password)));
        new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yaml"))
                .forEach(environment.getPropertySources()::addLast);
        BootstrapAdminProperties properties = Binder.get(environment)
                .bind("guardian.bootstrap-admin", BootstrapAdminProperties.class)
                .get();
        BootstrapAdminService service = new BootstrapAdminService(properties, users, locks, passwords, audit);
        transactions.executeWithoutResult(status -> service.run(new DefaultApplicationArguments()));
    }
}
