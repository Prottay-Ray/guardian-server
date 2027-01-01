package io.github.prottayray.guardian.server.support;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

// An identity provider that signs whatever a test wants, also what Keycloak would never send.
public final class SigningProvider implements AutoCloseable {

    // Below this path, it says that it is somebody else.
    public static final String OTHER_NAME = "/other";

    private static final int KEY_BITS = 2048;

    private final HttpServer server;
    private final RSAKey key = newKey();

    public SigningProvider() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        answer("/keys", new JWKSet(key.toPublicJWK()).toJSONObject());
        describe("", address());
        describe(OTHER_NAME, "https://somebody-else.test");
        server.start();
    }

    public String address() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    private void describe(String path, String issuer) {
        answer(
                path + "/.well-known/openid-configuration",
                Map.of(
                        "issuer", issuer,
                        "jwks_uri", address() + "/keys",
                        "authorization_endpoint", address() + "/authorize",
                        "token_endpoint", address() + "/token",
                        "subject_types_supported", List.of("public")));
    }

    public String sign(JWTClaimsSet claims) {
        return sign(claims, key);
    }

    public String signWithOtherKey(JWTClaimsSet claims) {
        return sign(claims, newKey());
    }

    private static String sign(JWTClaimsSet claims, RSAKey key) {
        try {
            SignedJWT token = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
            token.sign(new RSASSASigner(key));
            return token.serialize();
        } catch (JOSEException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(KEY_BITS).generate();
        } catch (JOSEException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void answer(String path, Map<String, Object> content) {
        byte[] body = JsonMapper.shared().writeValueAsString(content).getBytes(StandardCharsets.UTF_8);
        server.createContext(path, exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
