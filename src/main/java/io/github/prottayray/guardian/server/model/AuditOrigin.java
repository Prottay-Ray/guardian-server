package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.constant.LoggingKeys;
import io.github.prottayray.guardian.server.enums.AuditActor;
import io.github.prottayray.guardian.server.enums.SystemPart;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

// Who does something, and from where. Work in the background needs the origin of the request that started it.
public record AuditOrigin(
        AuditActor actor,
        @Nullable SystemPart systemPart,
        @Nullable Long actorId,
        @Nullable Long agentTokenId,
        @Nullable String address,
        @Nullable String requestId) {

    public static AuditOrigin current() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return new AuditOrigin(AuditActor.SYSTEM, null, null, null, null, null);
        }
        Optional<Caller> caller = Caller.current();
        Long agentTokenId = caller.map(Caller::agentTokenId).orElse(null);
        AuditActor known = agentTokenId == null ? AuditActor.PERSON : AuditActor.AGENT;
        return new AuditOrigin(
                caller.isPresent() ? known : AuditActor.UNKNOWN,
                null,
                caller.map(Caller::userId).orElse(null),
                agentTokenId,
                attributes.getRequest().getRemoteAddr(),
                MDC.get(LoggingKeys.REQUEST_ID));
    }

    // For what no person decided, such as what the identity provider says about somebody.
    public AuditOrigin bySystem(SystemPart part) {
        return new AuditOrigin(AuditActor.SYSTEM, part, null, null, address, requestId);
    }

    // For someone who proved who they are in another way than with a session.
    public AuditOrigin by(long userId) {
        return new AuditOrigin(AuditActor.PERSON, null, userId, null, address, requestId);
    }
}
