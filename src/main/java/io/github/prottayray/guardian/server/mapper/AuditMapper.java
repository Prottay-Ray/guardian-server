package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.AgentToken;
import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.entity.Environment;
import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.entity.Project;
import io.github.prottayray.guardian.server.entity.PublicationState;
import io.github.prottayray.guardian.server.model.AllowedNetwork;
import io.github.prottayray.guardian.server.model.AuditChange;
import io.github.prottayray.guardian.server.model.AuditEvent;
import io.github.prottayray.guardian.server.responsedto.AuditEventResponse;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

// Says what the audit log keeps of each entity.
public final class AuditMapper {

    private static final String NAME = "name";
    private static final String STATUS = "status";

    private AuditMapper() {}

    public static Map<String, String> describe(AppUser user) {
        return toMap(
                AuditChange.DISPLAY_NAME,
                user.getDisplayName(),
                "role",
                user.getRole(),
                STATUS,
                user.getStatus(),
                "emergency",
                user.isEmergency() ? true : null);
    }

    public static Map<String, String> describe(Environment environment) {
        return toMap(
                NAME,
                environment.getName(),
                AuditChange.DESCRIPTION,
                environment.getDescription(),
                STATUS,
                environment.getStatus());
    }

    public static Map<String, String> describe(ManagedService service) {
        return toMap(
                NAME,
                service.getName(),
                AuditChange.DESCRIPTION,
                service.getDescription(),
                STATUS,
                service.getStatus(),
                "credentialRotationGracePeriodMs",
                service.getCredentialRotationGracePeriodMs());
    }

    public static Map<String, String> describe(Project project) {
        return toMap(NAME, project.getName(), AuditChange.DESCRIPTION, project.getDescription());
    }

    public static Map<String, String> describe(Flow flow) {
        return toMap(
                NAME,
                flow.getName(),
                AuditChange.DESCRIPTION,
                flow.getDescription(),
                STATUS,
                flow.getStatus(),
                "projectId",
                flow.getProjectId());
    }

    public static Map<String, String> describe(AgentToken token) {
        return toMap(
                NAME,
                token.getName(),
                "expiresAt",
                token.getExpiresAt(),
                "readOnly",
                token.isReadOnly(),
                "projectIds",
                token.isAllProjects()
                        ? "all"
                        : token.getProjectIds().stream()
                                .sorted()
                                .map(String::valueOf)
                                .collect(Collectors.joining(", ")));
    }

    public static Map<String, String> describe(Collection<AllowedNetwork> networks) {
        return toMap(
                "networks",
                networks.stream()
                        .map(network -> network.range().toString())
                        .sorted()
                        .collect(Collectors.joining(", ")));
    }

    public static AuditEventResponse toResponse(AuditEvent event, @Nullable FlowPublication publication) {
        List<AuditChange> changes = publication == null
                ? event.changes()
                : AuditChange.between(describe(publication.getPreviousState()), describe(publication.getNewState()));
        return new AuditEventResponse(
                event.id(),
                event.at(),
                event.action(),
                event.actorType(),
                event.actorId(),
                event.actorName(),
                event.agentTokenId(),
                event.agentName(),
                event.address(),
                event.requestId(),
                event.objectType(),
                event.objectId(),
                event.objectName(),
                event.affectedUserId(),
                event.affectedUserName(),
                event.environmentId(),
                event.environmentName(),
                changes,
                event.publicationId());
    }

    private static Map<String, String> describe(@Nullable PublicationState state) {
        return state == null
                ? Map.of()
                : toMap(
                        "versionId",
                        state.flowVersionId(),
                        "audienceIds",
                        String.join(", ", state.audienceIds()),
                        "enforcementMode",
                        state.enforcementMode(),
                        "enabled",
                        state.enabled());
    }

    private static Map<String, String> toMap(@Nullable Object... fieldsAndValues) {
        Map<String, String> values = new HashMap<>();
        for (int index = 0; index < fieldsAndValues.length; index += 2) {
            Object value = fieldsAndValues[index + 1];
            if (value != null) {
                values.put(String.valueOf(fieldsAndValues[index]), value.toString());
            }
        }
        return values;
    }
}
