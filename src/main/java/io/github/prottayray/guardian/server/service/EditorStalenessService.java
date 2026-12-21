package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.model.EditedVersion;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EditorStalenessService {

    private final FlowVersionRepository versions;

    // A version written by the session itself is current even if Redis missed that save.
    public boolean isStale(EditorSession session) {
        EditedVersion base = session.base();
        if (base == null) {
            return false;
        }
        Optional<FlowVersion> written = versions.findByEditorSessionId(session.id());
        boolean latestIsKnown = versions.findFirstByFlowIdOrderByVersionDesc(
                        session.flow().id())
                .filter(latest -> latest.getId() == base.latestVersionId() || isSame(latest, written))
                .isPresent();
        boolean stale = !latestIsKnown || written.isEmpty() && hasChanged(base);
        log.debug("Editing session {} is stale: {}", session.id(), stale);
        return stale;
    }

    private boolean hasChanged(EditedVersion base) {
        return versions.findById(base.id())
                .filter(version -> version.getRevision() == base.revision())
                .isEmpty();
    }

    private static boolean isSame(FlowVersion latest, Optional<FlowVersion> written) {
        return written.filter(version -> version.getId().equals(latest.getId())).isPresent();
    }
}
