package io.github.prottayray.guardian.server.repository;

import java.sql.Timestamp;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

// The clock that all instances of the server share.
@Slf4j
@Repository
@RequiredArgsConstructor
public class DatabaseClockRepository {

    private final JdbcClient jdbc;

    // Not the start of the transaction, which can be long ago when it waited for a lock.
    public Instant now() {
        Instant now = jdbc.sql("select clock_timestamp()")
                .query(Timestamp.class)
                .single()
                .toInstant();
        log.trace("The database clock shows {}", now);
        return now;
    }
}
