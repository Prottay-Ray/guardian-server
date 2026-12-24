package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.model.SettingReference;
import io.github.prottayray.guardian.server.requestdto.PublishRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateSettingRequest;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import io.github.prottayray.guardian.server.service.FlowPublicationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.FLOW_SETTINGS)
@RequiredArgsConstructor
public class FlowSettingController {

    private final FlowPublicationService flowPublicationService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    FlowResponse publish(
            @PathVariable long flowId,
            @PathVariable long environmentId,
            @Valid @RequestBody PublishRequest request,
            SessionIdentity identity) {
        return flowPublicationService.publish(flowId, environmentId, request, identity);
    }

    @PutMapping("/{settingId}")
    FlowResponse update(
            @PathVariable long flowId,
            @PathVariable long environmentId,
            @PathVariable long settingId,
            @Valid @RequestBody UpdateSettingRequest request,
            SessionIdentity identity) {
        return flowPublicationService.update(new SettingReference(flowId, environmentId, settingId), request, identity);
    }

    @DeleteMapping("/{settingId}")
    FlowResponse remove(
            @PathVariable long flowId,
            @PathVariable long environmentId,
            @PathVariable long settingId,
            @RequestParam long revision,
            SessionIdentity identity) {
        return flowPublicationService.remove(
                new SettingReference(flowId, environmentId, settingId), revision, identity);
    }
}
