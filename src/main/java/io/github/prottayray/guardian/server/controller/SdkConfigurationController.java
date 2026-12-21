package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiDocumentation;
import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.SdkIdentity;
import io.github.prottayray.guardian.server.requestdto.ConfigurationPageRequest;
import io.github.prottayray.guardian.server.responsedto.ConfigurationPageResponse;
import io.github.prottayray.guardian.server.service.ConfigurationService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;

@RestController
@RequestMapping(ApiPaths.SDK_FLOW_VERSIONS)
@RequiredArgsConstructor
public class SdkConfigurationController {

    private final ConfigurationService configurationService;

    @GetMapping
    @Operation(summary = ApiDocumentation.PULL_SUMMARY, description = ApiDocumentation.PULL_DESCRIPTION)
    ConfigurationPageResponse getPage(
            @AuthenticationPrincipal SdkIdentity identity,
            @ParameterObject @Valid ConfigurationPageRequest page,
            WebRequest request) {
        // Spring has already prepared the 304 response when the ETag matches.
        if (page.cursor() == null
                && request.checkNotModified(configurationService.currentSnapshotId(identity.serviceId()))) {
            return null;
        }
        return configurationService.getPage(identity.serviceId(), page);
    }
}
