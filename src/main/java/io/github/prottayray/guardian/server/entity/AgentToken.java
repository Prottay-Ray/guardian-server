package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.model.AgentAccess;
import io.github.prottayray.guardian.server.model.AgentRefreshSecret;
import io.github.prottayray.guardian.server.model.AgentSecret;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import java.net.InetAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

// Lets a coding agent act for a person. Only the hash is stored, so nobody can read a token again.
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
    private boolean allProjects;

    @ElementCollection
    @CollectionTable(name = "agent_token_project", joinColumns = @JoinColumn(name = "token_id"))
    @Column(name = "project_id")
    private Set<Long> projectIds = new HashSet<>();

    private Instant createdAt;
    private Instant expiresAt;
    private Instant revokedAt;
    private Long revokedBy;
    private Instant lastUsedAt;

    @JdbcTypeCode(SqlTypes.INET)
    private InetAddress lastUsedAddress;

    // Null for a token that the person created in the console. Otherwise the token hash is renewed every hour.
    @Embedded
    private AgentRenewal renewal;

    public AgentToken(AppUser user, String name, String tokenHash, Instant createdAt, Duration lifetime) {
        this.userId = user.getId();
        this.authenticationVersion = user.getAuthenticationVersion();
        this.name = name;
        this.tokenHash = tokenHash;
        this.createdAt = createdAt;
        this.expiresAt = createdAt.plus(lifetime);
        this.allProjects = true;
    }

    public AgentToken limitedTo(@Nullable Set<Long> allowedProjectIds, boolean onlyReads) {
        allProjects = allowedProjectIds == null;
        projectIds = allowedProjectIds == null ? new HashSet<>() : new HashSet<>(allowedProjectIds);
        readOnly = onlyReads;
        return this;
    }

    public AgentToken renewableWith(AgentRenewal first) {
        renewal = first;
        return this;
    }

    public void renew(AgentSecret access, Instant accessExpiresAt, AgentRefreshSecret refresh) {
        tokenHash = access.hash();
        renewal = renewal.next(accessExpiresAt, refresh);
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
        return new AgentAccess(id, readOnly, allProjects ? null : Set.copyOf(projectIds));
    }
}
