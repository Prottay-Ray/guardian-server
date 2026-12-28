package io.github.prottayray.guardian.server.support;

import jakarta.persistence.EntityManagerFactory;
import java.util.stream.LongStream;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;

// Counts what a call sends to PostgreSQL.
public final class StatementCounter {

    private static final int ATTEMPTS = 3;

    private StatementCounter() {}

    // Statistics are about the whole server, which also looks for waiting versions every 2 seconds. So the least
    // counts.
    public static long count(EntityManagerFactory factory, Runnable call) {
        Statistics statistics = factory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        long least = LongStream.range(0, ATTEMPTS)
                .map(attempt -> {
                    statistics.clear();
                    call.run();
                    return statistics.getPrepareStatementCount();
                })
                .min()
                .orElseThrow();
        statistics.setStatisticsEnabled(false);
        return least;
    }
}
