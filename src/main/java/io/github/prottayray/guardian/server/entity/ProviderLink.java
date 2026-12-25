package io.github.prottayray.guardian.server.entity;

import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

// Who somebody is at the identity provider. The subject never changes there, unlike an email address.
@Embeddable
@Getter
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProviderLink {

    private String issuer;
    private String subject;
}
