package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiDocumentation;
import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.SdkIdentity;
import io.github.prottayray.guardian.server.requestdto.InstanceStateRequest;
import io.github.prottayray.guardian.server.requestdto.SdkVersionsRequest;
import io.github.prottayray.guardian.server.responsedto.SdkConfigurationResponse;
import io.github.prottayray.guardian.server.responsedto.SdkVersionsResponse;
import io.github.prottayray.guardian.server.service.ConfigurationService;
import io.github.prottayray.guardian.server.service.InstanceStateService;
import io.github.prottayray.guardian.server.service.SdkInstanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;

@Tag(name = "SDK", description = "Delivers flows to the SDK")
@SecurityRequirement(name = ApiDocumentation.SDK_SIGNATURE)
@RestController
@RequiredArgsConstructor
public class SdkConfigurationController {

    private final ConfigurationService configurationService;
    private final SdkInstanceService sdkInstanceService;
    private final InstanceStateService instanceStateService;

    @GetMapping(ApiPaths.SDK_FLOWS)
    @Operation(
            operationId = "pullFlows",
            summary = "Pull the settings of the flows that involve the calling service",
            description = ApiDocumentation.PULL_FLOWS)
    @Nullable SdkConfigurationResponse getFlows(
            @AuthenticationPrincipal SdkIdentity identity, HttpServletRequest httpRequest, WebRequest request) {
        SdkConfigurationResponse configuration = configurationService.getConfiguration(identity);
        sdkInstanceService.recordRequest(identity, httpRequest, configuration);
        // Weak, because deliveredAt always differs. Tomcat does not compress an answer with a strong one either.
        String etag = "W/\"" + configuration.snapshotId() + "\"";
        // Spring has already prepared the 304 response when it matches.
        return request.checkNotModified(etag) ? null : configuration;
    }

    @PostMapping(ApiPaths.SDK_INSTANCE_STATE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
            operationId = "reportInstanceState",
            summary = "Say what works in the calling instance and which stages got requests",
            description = ApiDocumentation.REPORT_STATE)
    void reportState(@AuthenticationPrincipal SdkIdentity identity, @RequestBody @Valid InstanceStateRequest report) {
        instanceStateService.record(identity, report);
    }

    @GetMapping(ApiPaths.SDK_FLOW_VERSIONS)
    @Operation(
            operationId = "pullFlowVersions",
            summary = "Pull flow versions by their IDs",
            description = ApiDocumentation.PULL_VERSIONS)
    SdkVersionsResponse getVersions(
            @AuthenticationPrincipal SdkIdentity identity, @ParameterObject @Valid SdkVersionsRequest request) {
        return configurationService.getVersions(identity, request.ids());
    }
}
