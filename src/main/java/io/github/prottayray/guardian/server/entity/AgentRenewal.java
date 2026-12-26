package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.model.AgentRefreshSecret;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

// How a program renews the token that its person agreed to in the browser.
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AgentRenewal {

    private String clientName;

    @Column(columnDefinition = "bpchar(64)")
    private String clientIdHash;

    private Instant accessExpiresAt;

    @Column(columnDefinition = "bpchar(64)")
    private String refreshFamilyHash;

    @Column(columnDefinition = "bpchar(64)")
    private String refreshHash;

    public AgentRenewal(
            @Nullable String clientName, String clientIdHash, Instant accessExpiresAt, AgentRefreshSecret refresh) {
        this.clientName = clientName;
        this.clientIdHash = clientIdHash;
        this.accessExpiresAt = accessExpiresAt;
        this.refreshFamilyHash = refresh.familyHash();
        this.refreshHash = refresh.hash();
    }

    AgentRenewal next(Instant newAccessExpiresAt, AgentRefreshSecret refresh) {
        return new AgentRenewal(clientName, clientIdHash, newAccessExpiresAt, refresh);
    }
}
