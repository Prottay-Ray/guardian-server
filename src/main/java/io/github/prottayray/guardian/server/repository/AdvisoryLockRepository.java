package io.github.prottayray.guardian.server.repository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Repository
@RequiredArgsConstructor
public class AdvisoryLockRepository {

    private final JdbcClient jdbc;

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockUntilCommit(String name) {
        jdbc.sql("select pg_advisory_xact_lock(hashtextextended(?, 0))")
                .param(name)
                .query()
                .listOfRows();
        log.debug("Acquired advisory lock {}", name);
    }
}
