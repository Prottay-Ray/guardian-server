package io.github.prottayray.guardian.server.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("guardian.bootstrap-admin")
public record BootstrapAdminProperties(String email, String displayName, String password) {

    @Override
    public String toString() {
        return "BootstrapAdminProperties[email=" + email + "]";
    }
}
