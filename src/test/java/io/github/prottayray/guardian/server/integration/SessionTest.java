package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.serializer.JdkSerializationRedisSerializer;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;

// The times are those of application.yaml. So that nobody has to wait, the stored session gets older instead.
class SessionTest extends IntegrationTest {

    private static final String KEY = "spring:session:sessions:";
    private static final Duration WITHOUT_USE = Duration.ofMinutes(30);
    private static final Duration AT_MOST = Duration.ofHours(24);
    private static final Duration MARGIN = Duration.ofMinutes(1);

    @Autowired
    private SessionRepository<? extends Session> sessions;

    private ApiClient person;

    @BeforeEach
    void signIn() {
        person = signedInAs("MEMBER");
    }

    @Test
    void whenSessionIsNotUsedFor30Minutes_thenItEnds() {
        setLastUse(sessions, WITHOUT_USE.minus(MARGIN));
        assertThat(status()).isEqualTo(200);

        setLastUse(sessions, WITHOUT_USE);
        assertThat(status()).isEqualTo(401);
    }

    @Test
    void whenSessionIsUsed_thenThe30MinutesStartAgain() {
        setLastUse(sessions, WITHOUT_USE.minus(MARGIN));
        assertThat(status()).isEqualTo(200);

        assertThat(Objects.requireNonNull(sessions.findById(sessionId())).getLastAccessedTime())
                .isAfter(Instant.now().minus(MARGIN));
        assertThat(redis.getExpire(KEY + sessionId()))
                .isBetween(WITHOUT_USE.minus(MARGIN).toSeconds(), WITHOUT_USE.toSeconds());
    }

    @Test
    void whenSessionIsUsedAllTheTime_thenItEndsAfter24Hours() {
        setStart(AT_MOST.minus(MARGIN));
        assertThat(status()).isEqualTo(200);
        assertThat(status()).isEqualTo(200);

        setStart(AT_MOST);
        assertThat(status()).isEqualTo(401);
        assertThat(redis.keys(KEY + "*")).isEmpty();
    }

    private int status() {
        return person.get("/api/v1/auth/me").status();
    }

    private String sessionId() {
        return redis.keys(KEY + "*").iterator().next().substring(KEY.length());
    }

    private <S extends Session> void setLastUse(SessionRepository<S> repository, Duration ago) {
        S session = Objects.requireNonNull(repository.findById(sessionId()));
        session.setLastAccessedTime(Instant.now().minus(ago));
        repository.save(session);
    }

    // Nothing in the program can change it, so this writes it as Spring Session does.
    private void setStart(Duration ago) {
        byte[] key = (KEY + sessionId()).getBytes(StandardCharsets.UTF_8);
        byte[] start = new JdkSerializationRedisSerializer()
                .serialize(Instant.now().minus(ago).toEpochMilli());
        Boolean isNewField = redis.execute((RedisCallback<Boolean>) connection ->
                connection.hashCommands().hSet(key, "creationTime".getBytes(StandardCharsets.UTF_8), start));
        assertThat(isNewField).isFalse();
    }
}
