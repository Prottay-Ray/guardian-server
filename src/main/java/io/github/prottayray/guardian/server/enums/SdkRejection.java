package io.github.prottayray.guardian.server.enums;

// Why a request of an SDK is refused. Only operators see this.
public enum SdkRejection {
    MALFORMED,
    TIMESTAMP,
    SERVICE,
    CREDENTIAL,
    NETWORK,
    SIGNATURE,
    NONCE
}
