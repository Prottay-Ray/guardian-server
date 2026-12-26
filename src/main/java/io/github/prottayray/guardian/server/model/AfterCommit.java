package io.github.prottayray.guardian.server.model;

import org.springframework.transaction.support.TransactionSynchronization;

// Never runs when the transaction is undone. The work must not fail, because the change is already made.
public record AfterCommit(Runnable work) implements TransactionSynchronization {

    @Override
    public void afterCommit() {
        work.run();
    }
}
