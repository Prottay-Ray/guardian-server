package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.SystemPart;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.AuditOrigin;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.repository.AuditEventRepository;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Writes the audit log. An entry belongs into the transaction of the change, so that neither exists without the other.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class AuditService {

    private final AuditEventRepository events;
    private final AuditLineService lines;

    public void record(AuditEntry entry) {
        record(entry, AuditOrigin.current());
    }

    public void record(AuditEntry entry, AuditOrigin origin) {
        add(entry, origin, null);
    }

    // Every change that lasts comes through here. So this stops an agent also where nobody thought of it.
    private void add(AuditEntry entry, AuditOrigin origin, @Nullable FlowPublication publication) {
        if (!entry.action().isOpenToAgents()) {
            Caller.current().ifPresent(Caller::requirePerson);
        }
        lines.writeAfterCommit(events.add(entry, origin), entry, origin, publication);
        log.debug("Recorded {}", entry.action());
    }

    // For what the deployment or the identity provider decides, not the person who signs in.
    public void recordBySystem(
            SystemPart part, AuditAction action, long userId, Map<String, String> before, Map<String, String> after) {
        AuditEntry change = AuditEntry.of(action, userId).changing(before, after);
        if (!change.changes().isEmpty()) {
            record(change, AuditOrigin.current().bySystem(part));
        }
    }

    // A field that something else has, such as a service of a project.
    public void record(
            AuditAction action, long objectId, String field, @Nullable Object before, @Nullable Object after) {
        record(AuditEntry.of(action, objectId).changing(field, before, after));
    }

    // For what users do to their own account while they are not signed in.
    public void recordByUser(AuditAction action, long userId) {
        record(AuditEntry.of(action, userId), AuditOrigin.current().by(userId));
    }

    public void recordPublication(FlowPublication publication) {
        AuditAction action = publication.getNewState() == null
                ? AuditAction.SETTING_REMOVED
                : publication.getPreviousState() == null ? AuditAction.SETTING_CREATED : AuditAction.SETTING_UPDATED;
        AuditEntry entry = AuditEntry.of(action, publication.getFlowId())
                .inEnvironment(publication.getEnvironmentId())
                .withPublication(publication.getId());
        add(entry, AuditOrigin.current(), publication);
    }

    // A request that changes nothing leaves no entry.
    public void recordChange(AuditAction action, long objectId, Map<String, String> before, Map<String, String> after) {
        recordChange(AuditEntry.of(action, objectId), before, after);
    }

    public void recordChange(AuditEntry entry, Map<String, String> before, Map<String, String> after) {
        AuditEntry change = entry.changing(before, after);
        if (!change.changes().isEmpty()) {
            record(change);
        }
    }

    // For what changes nothing in the database, like signing in or creating a link. Call it before it happens.
    @Transactional
    public void recordSeparately(AuditEntry entry, AuditOrigin origin) {
        record(entry, origin);
    }
}
