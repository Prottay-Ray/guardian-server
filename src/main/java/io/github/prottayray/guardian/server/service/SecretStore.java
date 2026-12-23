package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.ServiceCredential;
import io.github.prottayray.guardian.server.model.StoredSecret;

public interface SecretStore {

    StoredSecret store(long serviceId, byte[] secret);

    byte[] retrieve(ServiceCredential credential);
}
