package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.SystemPart;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.AuditOrigin;
import io.github.prottayray.guardian.server.properties.AuditProperties;
import io.github.prottayray.guardian.server.repository.AuditEventRepository;
import io.github.prottayray.guardian.server.repository.DatabaseClockRepository;
import java.time.Instant;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// The only component that removes entries of the audit log. Several instances can run it at the same time.
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditRetentionService {

    private final AuditProperties properties;
    private final AuditEventRepository events;
    private final AuditService audit;
    private final DatabaseClockRepository databaseClock;

    @Scheduled(cron = "0 17 3 * * *", zone = "UTC")
    @Transactional
    public void removeOldEvents() {
        Instant before = databaseClock.now().minus(properties.retention());
        long removed = events.removeBefore(before);
        if (removed > 0) {
            AuditEntry removal = AuditEntry.of(AuditAction.AUDIT_EVENTS_REMOVED, null)
                    .changing(Map.of(), Map.of("entriesBefore", before.toString(), "entries", Long.toString(removed)));
            audit.record(removal, AuditOrigin.current().bySystem(SystemPart.SCHEDULE));
        }
        log.info("Removed {} entries of the audit log from before {}", removed, before);
    }
}
