package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.entity.ServiceCredential;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.SdkRejection;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.SdkAuthenticationException;
import io.github.prottayray.guardian.server.model.AllowedNetwork;
import io.github.prottayray.guardian.server.model.NetworkRange;
import io.github.prottayray.guardian.server.model.SdkIdentity;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.model.SignedRequest;
import io.github.prottayray.guardian.server.properties.SdkProperties;
import io.github.prottayray.guardian.server.repository.AllowedNetworkRepository;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.repository.NonceRepository;
import io.github.prottayray.guardian.server.repository.ServiceCredentialRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class SdkAuthenticationService {

    private final ManagedServiceRepository services;
    private final EnvironmentRepository environments;
    private final ServiceCredentialRepository credentials;
    private final AllowedNetworkRepository allowedNetworks;
    private final NonceRepository nonces;
    private final RedisOutageService redis;
    private final MeterService meters;
    private final SecretEncryptionService secretEncryption;
    private final SdkProperties properties;
    private final Clock clock;

    public SdkIdentity authenticate(SignedRequest request, String signature, String address) {
        requireFresh(request.timestamp());
        ManagedService service = services.findByName(request.serviceName())
                .filter(ManagedService::isActive)
                .orElseThrow(() -> new SdkAuthenticationException(SdkRejection.SERVICE, "unknown or inactive service"));
        ServiceCredential credential = credentials
                .findByIdAndServiceId(parseNumber(request.credentialId()), service.getId())
                .orElseThrow(() -> new SdkAuthenticationException(
                        SdkRejection.CREDENTIAL, "unknown credential of service " + service.getId()));
        requireUsable(credential);
        requireAllowedNetwork(new ServiceEnvironment(service.getId(), credential.getEnvironmentId()), address);
        requireMasterKey(credential);
        if (!isSame(request.sign(secretEncryption.decrypt(credential)), signature)) {
            throw new SdkAuthenticationException(SdkRejection.SIGNATURE, "signature mismatch" + of(credential));
        }
        requireNewNonce(credential, request);
        log.debug("Authenticated service {} with credential {}", service.getId(), credential.getId());
        return new SdkIdentity(
                service.getId(),
                service.getName(),
                credential.getEnvironmentId(),
                credential.getId(),
                request.instanceId(),
                request.audienceId());
    }

    private void requireFresh(String timestamp) {
        long difference = Math.abs(clock.millis() - parseNumber(timestamp));
        if (difference > properties.timestampSkew().toMillis()) {
            throw new SdkAuthenticationException(SdkRejection.TIMESTAMP, "timestamp outside the accepted window");
        }
    }

    private void requireUsable(ServiceCredential credential) {
        if (!credential.isUsableAt(clock.instant())
                || !environments.existsByIdAndStatus(credential.getEnvironmentId(), EntityStatus.ACTIVE)) {
            throw new SdkAuthenticationException(
                    SdkRejection.CREDENTIAL, "expired, revoked or inactive environment" + of(credential));
        }
    }

    private void requireAllowedNetwork(ServiceEnvironment target, String address) {
        List<NetworkRange> ranges =
                allowedNetworks.find(target).stream().map(AllowedNetwork::range).toList();
        if (!NetworkRange.allows(ranges, address)) {
            throw new SdkAuthenticationException(SdkRejection.NETWORK, "address in no allowed network of " + target);
        }
    }

    private void requireMasterKey(ServiceCredential credential) {
        if (!secretEncryption.hasKeyOf(credential)) {
            throw new SdkAuthenticationException(
                    SdkRejection.CREDENTIAL,
                    "the master key %s of credential %d is not configured"
                            .formatted(secretEncryption.keyIdOf(credential), credential.getId()));
        }
    }

    private static boolean isSame(String expected, String actual) {
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }

    private static String of(ServiceCredential credential) {
        return " of credential %d of service %d".formatted(credential.getId(), credential.getServiceId());
    }

    /*
     * While Redis is down, a request that only reads goes on without this check, so that applications can start.
     * Whoever repeats it gets an answer that they could already read, and only until the timestamp is too old.
     */
    private void requireNewNonce(ServiceCredential credential, SignedRequest request) {
        // A timestamp can be one skew ahead and stay valid until one skew behind, hence twice the skew.
        Duration ttl = properties.timestampSkew().multipliedBy(2).plusSeconds(1);
        Optional<Boolean> reserved = redis.ask(() -> nonces.reserve(credential.getId(), request.nonce(), ttl));
        if (reserved.isEmpty()) {
            if (!HttpMethod.GET.matches(request.method())) {
                throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "A required data store is unavailable");
            }
            meters.countWithoutRedis();
        } else if (!reserved.get()) {
            throw new SdkAuthenticationException(SdkRejection.NONCE, "nonce reuse" + of(credential));
        }
    }

    private static long parseNumber(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            throw new SdkAuthenticationException(SdkRejection.MALFORMED, "malformed number", exception);
        }
    }
}
