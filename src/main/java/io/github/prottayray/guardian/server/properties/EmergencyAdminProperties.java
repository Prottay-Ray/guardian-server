package io.github.prottayray.guardian.server.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

// Creates another administrator with a password at the next start, when nobody can sign in any more.
@ConfigurationProperties("guardian.emergency-admin")
public record EmergencyAdminProperties(String email, String password) {

    @Override
    public String toString() {
        return "EmergencyAdminProperties[hidden]";
    }
}
