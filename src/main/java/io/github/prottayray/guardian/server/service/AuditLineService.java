package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.PublicationState;
import io.github.prottayray.guardian.server.mapper.AuditEventMapper;
import io.github.prottayray.guardian.server.model.AfterCommit;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.AuditLine;
import io.github.prottayray.guardian.server.model.AuditOrigin;
import io.github.prottayray.guardian.server.properties.AuditProperties;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.core.json.JsonWriteFeature;
import tools.jackson.databind.json.JsonMapper;

/*
 * Writes each entry of the audit log also into the log of the server. After a restore from a backup, only these lines
 * say what has changed since. The logger writes nothing else, so that they can be found by its name.
 */
@Slf4j(topic = "guardian.audit")
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class AuditLineService {

    private final AuditProperties properties;
    private final FlowVersionRepository versions;
    private final JsonMapper jsonMapper;

    // A value that somebody entered can neither start a line nor control a terminal, because all of that is escaped.
    public AuditLineService(AuditProperties properties, FlowVersionRepository versions, JsonMapper jsonMapper) {
        this.properties = properties;
        this.versions = versions;
        this.jsonMapper =
                jsonMapper.rebuild().enable(JsonWriteFeature.ESCAPE_NON_ASCII).build();
    }

    // Prepares the line now, because a failure after the commit would be reported for a change that was made.
    public void writeAfterCommit(
            AuditEntry.Stored stored, AuditEntry entry, AuditOrigin origin, @Nullable FlowPublication publication) {
        if (!properties.logLines()) {
            return;
        }
        AuditLine line = AuditEventMapper.toLine(stored, entry, origin, publication, findNumbers(publication));
        String text = jsonMapper.writeValueAsString(line);
        TransactionSynchronizationManager.registerSynchronization(new AfterCommit(() -> log.info("{}", text)));
    }

    private Map<Long, Integer> findNumbers(@Nullable FlowPublication publication) {
        if (publication == null) {
            return Map.of();
        }
        return versions.findNumbers(Stream.of(publication.getPreviousState(), publication.getNewState())
                .filter(Objects::nonNull)
                .map(PublicationState::flowVersionId)
                .collect(Collectors.toSet()));
    }
}
