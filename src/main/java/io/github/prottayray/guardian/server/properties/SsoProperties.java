package io.github.prottayray.guardian.server.properties;

import jakarta.validation.constraints.AssertTrue;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

// Deployment tools often pass empty values for settings that nobody filled in, so those get their default here.
@Validated
@ConfigurationProperties("guardian.sso")
public record SsoProperties(
        Boolean enabled,
        String issuer,
        String clientId,
        String clientSecret,
        String name,
        List<String> scopes,
        Boolean trustEmails,
        Boolean createAccounts,
        String groupsClaim,
        String adminGroup) {

    // Without HTTPS, somebody in the network could pretend to be the provider. Only a test runs one on this computer.
    private static final Pattern ISSUER =
            Pattern.compile("https://[^\\s?#@]+|http://(localhost|127\\.0\\.0\\.1)(:\\d+)?(/[^\\s?#@]*)?");
    // These issuers of Microsoft are for the accounts of every company.
    private static final Pattern FOR_EVERY_COMPANY = Pattern.compile(".*/(common|organizations|consumers)(/.*)?");
    private static final String GOOGLE = "https://accounts.google.com";

    public SsoProperties {
        enabled = Objects.requireNonNullElse(enabled, false);
        issuer = Objects.requireNonNullElse(issuer, "").trim();
        name = StringUtils.hasText(name) ? name : "Company account";
        scopes = scopes == null || scopes.isEmpty() ? List.of("openid", "email", "profile") : List.copyOf(scopes);
        trustEmails = Objects.requireNonNullElse(trustEmails, false);
        createAccounts = Objects.requireNonNullElse(createAccounts, false);
        groupsClaim = StringUtils.hasText(groupsClaim) ? groupsClaim : "groups";
        adminGroup = Objects.requireNonNullElse(adminGroup, "").trim();
    }

    @AssertTrue(message = "GUARDIAN_SSO_ISSUER must be an HTTPS address, without a query") public boolean isIssuerValid() {
        return !enabled || ISSUER.matcher(issuer).matches();
    }

    @AssertTrue(message = "GUARDIAN_SSO_CLIENT_ID and GUARDIAN_SSO_CLIENT_SECRET are required") public boolean isClientComplete() {
        return !enabled || StringUtils.hasText(clientId) && StringUtils.hasText(clientSecret);
    }

    @AssertTrue(message = "GUARDIAN_SSO_SCOPES must contain openid") public boolean isScopeForSignIn() {
        return scopes.contains("openid");
    }

    @AssertTrue(message = "GUARDIAN_SSO_ISSUER must be for your company only, not for the accounts of every company") public boolean isIssuerOfOneCompany() {
        return !enabled || !FOR_EVERY_COMPANY.matcher(issuer).matches();
    }

    // Everyone in the world can have an account there.
    @AssertTrue(message = "GUARDIAN_SSO_CREATE_ACCOUNTS cannot be used with Google, because it would let in everyone") public boolean isCreationSafe() {
        return !enabled || !createAccounts || !issuer.startsWith(GOOGLE);
    }

    // Then the provider decides who is an administrator, and nobody can change it here.
    public boolean managesRoles() {
        return enabled && !adminGroup.isEmpty();
    }

    @Override
    public String toString() {
        return "SsoProperties[enabled=" + enabled + ", issuer=" + issuer + "]";
    }
}
