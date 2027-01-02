package io.github.prottayray.guardian.server.support;

import static org.awaitility.Awaitility.await;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

// Stops requests in the middle, where the database makes them wait, so that a race has the same result every time.
public final class RequestsInOneMoment {

    private final JdbcClient jdbc;
    private final TransactionTemplate transaction;

    public RequestsInOneMoment(JdbcClient jdbc, TransactionTemplate transaction) {
        this.jdbc = jdbc;
        this.transaction = transaction;
    }

    // The change is there for everything that a request asks after the lock.
    public List<ApiClient.Response> send(String lock, Runnable change, List<Supplier<ApiClient.Response>> requests) {
        List<CompletableFuture<ApiClient.Response>> answers = transaction.execute(status -> {
            jdbc.sql(lock).update();
            List<CompletableFuture<ApiClient.Response>> sent =
                    requests.stream().map(CompletableFuture::supplyAsync).toList();
            await().until(() -> waiting() == requests.size());
            change.run();
            return sent;
        });
        return answers.stream().map(CompletableFuture::join).toList();
    }

    // Without the job that looks for versions to start, which can wait for the same lock.
    private int waiting() {
        return jdbc.sql("""
                        select count(distinct pid) from pg_locks join pg_stat_activity using (pid)
                        where not granted and query not like '%started_at is null%'
                        """).query(Integer.class).single();
    }
}
