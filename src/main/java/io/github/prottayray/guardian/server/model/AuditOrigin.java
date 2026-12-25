package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.constant.LoggingKeys;
import io.github.prottayray.guardian.server.enums.AuditActor;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

// Who does something, and from where. Work in the background needs the origin of the request that started it.
public record AuditOrigin(
        AuditActor actor,
        @Nullable Long actorId,
        @Nullable String address,
        @Nullable String requestId) {

    public static AuditOrigin current() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return new AuditOrigin(AuditActor.SYSTEM, null, null, null);
        }
        Optional<Long> userId = SessionIdentity.current().map(SessionIdentity::userId);
        return new AuditOrigin(
                userId.isPresent() ? AuditActor.PERSON : AuditActor.UNKNOWN,
                userId.orElse(null),
                attributes.getRequest().getRemoteAddr(),
                MDC.get(LoggingKeys.REQUEST_ID));
    }

    // For someone who proved who they are in another way than with a session.
    public AuditOrigin by(long userId) {
        return new AuditOrigin(AuditActor.PERSON, userId, address, requestId);
    }
}
