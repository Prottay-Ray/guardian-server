package io.github.prottayray.guardian.server.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
public abstract class IntegrationTest {

    protected static final String PASSWORD = "correct-horse-battery";
    private static String passwordHash;

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    protected StringRedisTemplate redis;

    @LocalServerPort
    private int port;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void resetState() {
        jdbc.sql("truncate app_user, service, flow, flow_version restart identity cascade")
                .update();
        redis.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });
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

    protected ApiClient signedInAs(String role) {
        String email = role.toLowerCase() + "@guardian.test";
        createUser(email, role);
        return signIn(email);
    }
}
