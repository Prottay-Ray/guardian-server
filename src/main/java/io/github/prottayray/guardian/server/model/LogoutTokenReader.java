package io.github.prottayray.guardian.server.model;

@FunctionalInterface
public interface LogoutTokenReader {

    // Throws an IllegalArgumentException when the token is not from the provider or not for this.
    SsoLogout read(String token);
}
