package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.support.IntegrationTest;
import io.github.prottayray.guardian.server.support.TestCertificates;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

// All tests use encrypted connections and a user of Redis with few rights. This one proves that they really do.
class EncryptedConnectionTest extends IntegrationTest {

    @Autowired
    private StringRedisTemplate guardianRedis;

    @Autowired
    private JdbcConnectionDetails database;

    @Test
    void whenGuardianUsesRedis_thenItsUserHasOnlyTheRightsItNeeds() {
        guardianRedis.opsForValue().set("SDK:NONCE:1", "1");

        assertThat(redis.opsForValue().get("SDK:NONCE:1")).isEqualTo("1");
        assertThatThrownBy(() -> guardianRedis.opsForValue().set("other", "1"))
                .rootCause()
                .hasMessageContaining("NOPERM");
        assertThatThrownBy(() -> guardianRedis.keys("SDK:*")).rootCause().hasMessageContaining("NOPERM");
        assertThatThrownBy(() -> guardianRedis.execute((RedisCallback<Object>) connection -> {
                    connection.serverCommands().flushDb();
                    return null;
                }))
                .rootCause()
                .hasMessageContaining("NOPERM");
    }

    @Test
    void whenGuardianUsesPostgres_thenConnectionIsEncryptedAndVerified() {
        assertThat(jdbc.sql("select ssl from pg_stat_ssl where pid = pg_backend_pid()")
                        .query(Boolean.class)
                        .single())
                .isTrue();
        String url = database.getJdbcUrl();
        assertThat(url).contains("sslmode=verify-full");

        JdbcClient impostor = JdbcClient.create(new DriverManagerDataSource(
                url.replace(TestCertificates.AUTHORITY_FILE, TestCertificates.OTHER_AUTHORITY_FILE),
                database.getUsername(),
                database.getPassword()));

        assertThatThrownBy(() -> impostor.sql("select 1").query(Integer.class).single())
                .isInstanceOf(DataAccessException.class)
                .hasStackTraceContaining("PKIX path");
    }
}
