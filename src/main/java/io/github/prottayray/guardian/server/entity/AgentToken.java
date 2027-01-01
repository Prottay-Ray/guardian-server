package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.model.AgentAccess;
import io.github.prottayray.guardian.server.model.AgentRefreshSecret;
import io.github.prottayray.guardian.server.model.AgentSecret;
import io.github.prottayray.guardian.server.model.FlowSelection;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.net.InetAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

// Only the hash is stored, so nobody can read a token again.
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AgentToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private String name;

    @Column(columnDefinition = "bpchar(64)")
    private String tokenHash;

    private long authenticationVersion;
    private boolean readOnly;
    private boolean readsAuditLog;

    @Embedded
    private AgentReach reach;

    private Instant createdAt;
    private Instant expiresAt;
    private @Nullable Instant revokedAt;
    private @Nullable Long revokedBy;
    private @Nullable Instant lastUsedAt;

    @JdbcTypeCode(SqlTypes.INET)
    private @Nullable InetAddress lastUsedAddress;

    // Null for a token that the person created in the console. Otherwise the token hash is renewed every hour.
    @Embedded
    private @Nullable AgentRenewal renewal;

    public AgentToken(AppUser user, String name, String tokenHash, Instant createdAt, Duration lifetime) {
        this.userId = user.getId();
        this.authenticationVersion = user.getAuthenticationVersion();
        this.name = name;
        this.tokenHash = tokenHash;
        this.createdAt = createdAt;
        this.expiresAt = createdAt.plus(lifetime);
        this.reach = new AgentReach(null);
    }

    public AgentToken limitedTo(@Nullable FlowSelection selection, boolean onlyReads) {
        reach = new AgentReach(selection);
        readOnly = onlyReads;
        return this;
    }

    public AgentToken withAuditLog(boolean allowed) {
        readsAuditLog = allowed;
        return this;
    }

    public AgentToken renewableWith(AgentRenewal first) {
        renewal = first;
        return this;
    }

    public void renew(AgentSecret access, Instant accessExpiresAt, AgentRefreshSecret refresh) {
        tokenHash = access.hash();
        renewal = requireRenewal().next(accessExpiresAt, refresh);
    }

    // For a token that was found by what only a renewable one has.
    public AgentRenewal requireRenewal() {
        return Objects.requireNonNull(renewal);
    }

    public boolean isRenewable() {
        return renewal != null;
    }

    public @Nullable String clientName() {
        return renewal == null ? null : renewal.getClientName();
    }

    // The agent has to renew it then. Everything it was allowed still holds.
    public boolean isOutdatedAt(Instant now) {
        return renewal != null && !now.isBefore(renewal.getAccessExpiresAt());
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isExpiredAt(Instant now) {
        return !now.isBefore(expiresAt);
    }

    // A change of the password, role or status of the account ends its tokens together with its sessions.
    public boolean belongsTo(AppUser user) {
        return user.isActive() && user.getAuthenticationVersion() == authenticationVersion;
    }

    public void revoke(@Nullable Long actorId, Instant now) {
        revokedAt = now;
        revokedBy = actorId;
    }

    public AgentAccess toAccess() {
        return new AgentAccess(id, readOnly, readsAuditLog, reach.toSelection());
    }
}
