package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.SettingReference;
import io.github.prottayray.guardian.server.requestdto.CancelPublicationRequest;
import io.github.prottayray.guardian.server.requestdto.PublishRequest;
import io.github.prottayray.guardian.server.requestdto.RemoveSettingRequest;
import io.github.prottayray.guardian.server.requestdto.StartVersionRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateSettingRequest;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import io.github.prottayray.guardian.server.service.FlowSettingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Flow settings", description = "Which version of a flow runs where, how, and for whom")
@RestController
@RequestMapping(ApiPaths.FLOW_SETTINGS)
@RequiredArgsConstructor
public class FlowSettingController {

    private final FlowSettingService settings;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createSetting", summary = "Publish a flow to an environment or to some of its audiences")
    @ApiErrors({
        ErrorCode.FLOW_ARCHIVED,
        ErrorCode.SETTING_EXISTS,
        ErrorCode.VERSION_NOT_FINALIZED,
        ErrorCode.NOTHING_ENABLED,
        ErrorCode.FLOW_INVALID
    })
    FlowResponse publish(
            @PathVariable long flowId,
            @PathVariable long environmentId,
            @Valid @RequestBody PublishRequest request,
            Caller caller) {
        return settings.publish(flowId, environmentId, request, caller);
    }

    @PutMapping("/{settingId}")
    @Operation(
            operationId = "updateSetting",
            summary = "Change a setting",
            description =
                    "Send the `revision` that the change is based on. When it is no longer the current one, the answer is `STALE_EDIT`.")
    @ApiErrors({
        ErrorCode.FLOW_ARCHIVED,
        ErrorCode.SETTING_EXISTS,
        ErrorCode.STALE_EDIT,
        ErrorCode.VERSION_NOT_FINALIZED,
        ErrorCode.NOTHING_ENABLED,
        ErrorCode.FLOW_INVALID
    })
    FlowResponse update(
            @PathVariable long flowId,
            @PathVariable long environmentId,
            @PathVariable long settingId,
            @Valid @RequestBody UpdateSettingRequest request,
            Caller caller) {
        return settings.update(new SettingReference(flowId, environmentId, settingId), request, caller);
    }

    // Not a DELETE, because a comment does not belong in an address and proxies may drop the body of a DELETE.
    @PostMapping("/{settingId}/remove")
    @Operation(
            operationId = "removeSetting",
            summary = "Remove a setting",
            description =
                    "The flow no longer runs there, or runs with the setting for the whole environment. The history keeps an entry with the comment.")
    @ApiErrors({ErrorCode.FLOW_ARCHIVED, ErrorCode.STALE_EDIT})
    FlowResponse remove(
            @PathVariable long flowId,
            @PathVariable long environmentId,
            @PathVariable long settingId,
            @Valid @RequestBody RemoveSettingRequest request,
            Caller caller) {
        return settings.remove(new SettingReference(flowId, environmentId, settingId), request, caller);
    }

    @PostMapping("/{settingId}/start")
    @Operation(
            operationId = "startVersion",
            summary = "Start the version of a setting without waiting any longer",
            description =
                    "New runs use it at once, also in instances that do not have it yet or cannot use it. Those go on with the previous version when they have one, and otherwise answer 503 in ENFORCE. Changes nothing when the version has started already.")
    @ApiErrors({ErrorCode.FLOW_ARCHIVED, ErrorCode.STALE_EDIT})
    FlowResponse start(
            @PathVariable long flowId,
            @PathVariable long environmentId,
            @PathVariable long settingId,
            @Valid @RequestBody StartVersionRequest request,
            Caller caller) {
        return settings.startAnyway(new SettingReference(flowId, environmentId, settingId), request, caller);
    }

    @PostMapping("/{settingId}/cancel")
    @Operation(
            operationId = "cancelPublication",
            summary = "Cancel a publication while its version waits",
            description =
                    "Goes back to the setting from before, or removes it when there was none. A mode or a switch that somebody made less strict in the meantime stays. The version from before waits first when services can no longer load it. When the version has started already, the answer is `ALREADY_STARTED`.")
    @ApiErrors({
        ErrorCode.FLOW_ARCHIVED,
        ErrorCode.SETTING_EXISTS,
        ErrorCode.STALE_EDIT,
        ErrorCode.ALREADY_STARTED,
        ErrorCode.FLOW_INVALID
    })
    FlowResponse cancel(
            @PathVariable long flowId,
            @PathVariable long environmentId,
            @PathVariable long settingId,
            @Valid @RequestBody CancelPublicationRequest request,
            Caller caller) {
        return settings.cancel(new SettingReference(flowId, environmentId, settingId), request, caller);
    }
}
