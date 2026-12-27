package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.constant.HeaderNames;
import io.github.prottayray.guardian.server.model.KnownFlow;
import io.github.prottayray.guardian.server.model.SdkIdentity;
import io.github.prottayray.guardian.server.model.SdkInstance;
import io.github.prottayray.guardian.server.responsedto.FlowConfigurationResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceInstanceResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

public final class SdkInstanceMapper {

    // Example: guardian-java-sdk/1.4.0
    private static final Pattern SDK = Pattern.compile("(guardian-[a-z]{1,20}-sdk)/([A-Za-z0-9.+_-]{1,64})(?: .*)?");
    // Compression at a proxy turns the ETag into a weak one.
    private static final Pattern ETAG = Pattern.compile("(?:W/)?\"([0-9a-f]{64})\"");

    private SdkInstanceMapper() {}

    public static SdkInstance toInstance(SdkIdentity identity, HttpServletRequest request, Instant now) {
        Matcher sdk = SDK.matcher(header(request, HeaderNames.USER_AGENT));
        boolean known = sdk.matches();
        Matcher etag = ETAG.matcher(header(request, HeaderNames.IF_NONE_MATCH));
        return new SdkInstance(
                identity.instanceId(),
                identity.audienceId(),
                request.getRemoteAddr(),
                identity.credentialId(),
                known ? sdk.group(1) : null,
                known ? sdk.group(2) : null,
                etag.matches() ? etag.group(1) : null,
                now);
    }

    public static List<KnownFlow> toKnownFlows(List<FlowConfigurationResponse> flows) {
        return flows.stream()
                .map(flow -> new KnownFlow(
                        flow.id(),
                        flow.publishedVersionId(),
                        flow.nextVersionId(),
                        flow.enforcementMode(),
                        flow.enabled(),
                        flow.versionIds()))
                .toList();
    }

    public static ServiceInstanceResponse toResponse(SdkInstance instance, boolean connected) {
        return new ServiceInstanceResponse(
                instance.id(),
                connected,
                instance.lastSeenAt(),
                instance.address(),
                instance.audienceId(),
                instance.credentialId(),
                instance.sdkName(),
                instance.sdkVersion());
    }

    private static String header(HttpServletRequest request, String name) {
        @Nullable String value = request.getHeader(name);
        return Objects.requireNonNullElse(value, "");
    }
}
