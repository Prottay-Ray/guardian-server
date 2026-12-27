package io.github.prottayray.guardian.server.support;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.service.RedisOutageService;
import io.github.prottayray.guardian.server.service.RejectionLogService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.redis.connection.DataType;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
public abstract class IntegrationTest {

    protected static final String PASSWORD = "correct-horse-battery";
    protected static final long MAIN = 1;
    protected static final long DEVELOPMENT = 1;
    protected static final long STAGING = 2;
    protected static final long PRODUCTION = 3;
    protected static final Map<String, Long> IN_DEVELOPMENT = Map.of("environmentId", DEVELOPMENT);
    private static String passwordHash;

    @Autowired
    protected JdbcClient jdbc;

    protected final StringRedisTemplate redis = RedisServer.unlimited();

    @Autowired
    private RedisOutageService outage;

    @Autowired
    private RejectionLogService rejections;

    @LocalServerPort
    private int port;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @DynamicPropertySource
    static void useRedis(DynamicPropertyRegistry properties) {
        RedisServer.addProperties(properties);
    }

    @BeforeEach
    void resetState() {
        waitForRedis();
        clearStores();
        if (!ErrorDocumentation.isLoaded()) {
            ErrorDocumentation.load(signedInAs("ADMIN").get("/v3/api-docs").json());
            clearStores();
        }
    }

    @AfterEach
    void verifyThatErrorsAreDocumented() {
        ErrorDocumentation.verify();
    }

    // Otherwise a request that was refused in the test before is only counted. The first call counts what is new.
    protected void forgetRejections() {
        rejections.summarize();
        rejections.summarize();
    }

    // After an outage, the server uses Redis again as soon as it notices that it works.
    protected void waitForRedis() {
        Instant latest = Instant.now().plusSeconds(20);
        while (!outage.wasReached() || outage.ask(() -> true).isEmpty()) {
            assertThat(Instant.now()).isBefore(latest);
            LockSupport.parkNanos(Duration.ofMillis(50).toNanos());
        }
    }

    private void clearStores() {
        clearDatabase();
        redis.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });
        // As if the server had been there for a long time. So a version without instances starts at once.
        listenSince(Instant.now().minus(Duration.ofHours(1)));
    }

    // The server looks for waiting versions all the time. When both wait for each other, PostgreSQL ends one of them.
    private void clearDatabase() {
        try {
            truncateTables();
        } catch (PessimisticLockingFailureException deadlock) {
            truncateTables();
        }
        jdbc.sql("""
                        insert into environment (name, type)
                        values ('Development', 'DEVELOPMENT'), ('Staging', 'STAGING'), ('Production', 'PRODUCTION')
                        """).update();
        jdbc.sql("insert into project (name) values ('Main')").update();
    }

    private void truncateTables() {
        // Triggers protect what a finalized version and the history consist of. Only a superuser can switch them off.
        jdbc.sql("""
                        do $$ begin
                          set local session_replication_role = replica;
                          truncate app_user, service, flow, flow_version restart identity cascade;
                        end $$
                        """).update();
    }

    protected void listenSince(Instant time) {
        redis.opsForValue().set("SDK:LISTENING_SINCE", Long.toString(time.toEpochMilli()));
    }

    protected ApiClient anonymous() {
        return new ApiClient(port);
    }

    protected long createUser(String email, String role) {
        if (passwordHash == null) {
            passwordHash = passwordEncoder.encode(PASSWORD);
        }
        return jdbc.sql("""
                        insert into app_user (email, display_name, password_hash, role, status)
                        values (?, ?, ?, ?::user_role, 'ACTIVE') returning id
                        """)
                .params(email, email, passwordHash, role)
                .query(Long.class)
                .single();
    }

    protected ApiClient signIn(String email) {
        ApiClient client = anonymous();
        if (client.login(email, PASSWORD).status() != 204) {
            throw new IllegalStateException("Sign-in failed for " + email);
        }
        return client;
    }

    // Someone with one of the access levels is a member of the project "Main".
    protected ApiClient signedInAs(String roleOrLevel) {
        String email = roleOrLevel.toLowerCase() + "@guardian.test";
        if (List.of("ADMIN", "MEMBER").contains(roleOrLevel)) {
            createUser(email, roleOrLevel);
        } else {
            addToProject(MAIN, createUser(email, "MEMBER"), roleOrLevel);
        }
        return signIn(email);
    }

    protected void forgetPasswordConfirmations() {
        redis.keys("spring:session:sessions:*").stream()
                .filter(key -> redis.type(key) == DataType.HASH)
                .forEach(key -> redis.opsForHash().delete(key, "sessionAttr:guardian.authenticatedAt"));
    }

    protected void addToProject(long projectId, long userId, String level) {
        jdbc.sql("insert into project_member (project_id, user_id, access_level) values (?, ?, ?::access_level)")
                .params(projectId, userId, level)
                .update();
    }
}
