package io.github.prottayray.guardian.server.model;

// How many credentials are encrypted with a master key.
public interface MasterKeyUse {

    String getKeyId();

    long getCredentials();
}
