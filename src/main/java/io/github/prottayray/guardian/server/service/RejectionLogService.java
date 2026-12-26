package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.model.RejectionKind;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/*
 * Writes into the log which requests of SDKs were refused, and from where. Everybody can send such requests, so equal
 * ones are one line when they begin, and then one line a minute with their number.
 */
@Slf4j
@Service
public class RejectionLogService {

    private static final long SUMMARY_MILLIS = 60_000;
    // Somebody with many addresses fills neither the log nor the memory.
    private static final int MOST_KINDS = 100;

    // How many there were since the last line about them.
    private final Map<RejectionKind, Long> unreported = new ConcurrentHashMap<>();
    private final AtomicLong fromOthers = new AtomicLong();

    // The reason must not contain anything that a caller can choose freely, because each one has its own line.
    public void record(String reason, String address) {
        RejectionKind kind = new RejectionKind(reason, address);
        if (!unreported.containsKey(kind) && unreported.size() >= MOST_KINDS) {
            fromOthers.incrementAndGet();
        } else if (unreported.merge(kind, 0L, (count, first) -> count + 1) == 0) {
            log.warn("Rejected SDK request from {}: {}", address, reason);
        }
    }

    @Scheduled(fixedDelay = SUMMARY_MILLIS)
    public void summarize() {
        for (RejectionKind kind : unreported.keySet()) {
            long count = unreported.replace(kind, 0L);
            if (count > 0) {
                log.warn("Rejected {} more SDK requests from {}: {}", count, kind.address(), kind.reason());
            } else {
                unreported.remove(kind, 0L);
            }
        }
        long others = fromOthers.getAndSet(0);
        if (others > 0) {
            log.warn("Rejected {} SDK requests from further addresses", others);
        }
    }
}
