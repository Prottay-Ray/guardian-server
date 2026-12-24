package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.util.Base64Url;
import io.github.prottayray.guardian.server.util.Hashing;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;

// Path and query are the raw, percent-encoded values from the request line.
public record SignedRequest(
        String method,
        String path,
        String query,
        byte[] body,
        String serviceName,
        String credentialId,
        String timestamp,
        String nonce,
        String instanceId,
        @Nullable String audienceId) {

    private static final String SCHEME = "GUARDIAN-HMAC-SHA256-V1";
    private static final String ALGORITHM = "HmacSHA256";
    private static final String PARAMETER_SEPARATOR = "&";

    public String canonicalForm() {
        return String.join(
                "\n",
                SCHEME,
                method,
                path,
                canonicalQuery(),
                Hashing.sha256Hex(body),
                serviceName,
                credentialId,
                timestamp,
                nonce,
                instanceId,
                Objects.requireNonNullElse(audienceId, ""));
    }

    public String sign(byte[] secret) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret, ALGORITHM));
            return Base64Url.encode(mac.doFinal(canonicalForm().getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("The request cannot be signed", exception);
        }
    }

    private String canonicalQuery() {
        if (query == null || query.isEmpty()) {
            return "";
        }
        String[] parameters = query.split(PARAMETER_SEPARATOR);
        Arrays.sort(parameters);
        return String.join(PARAMETER_SEPARATOR, parameters);
    }
}
