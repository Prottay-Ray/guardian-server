package io.github.prottayray.guardian.server.responsedto;

public record IssuedCredentialResponse(long credentialId, long environmentId, String serviceName, String secret) {

    @Override
    public String toString() {
        return "IssuedCredentialResponse[credentialId=" + credentialId + "]";
    }
}
