package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.util.Hashing;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/*
 * A stage together with what decides which requests it gets: its service and its matcher, as a hash. When a version
 * changes one of them, requests of before say nothing about the stage any more.
 */
public record WatchedStage(FlowEnvironment flow, UUID stageKey, String requestHash) {

    public static WatchedStage of(FlowEnvironment flow, StageNode stage) {
        String matcher = stage.identifier() == null ? null : stage.identifier().requestMatcher();
        return new WatchedStage(flow, stage.stageKey(), hash(stage.requiredServiceId(), matcher));
    }

    public static WatchedStage of(long environmentId, DeliveredStage stage) {
        return new WatchedStage(
                new FlowEnvironment(stage.flowId(), environmentId),
                stage.stageKey(),
                hash(stage.serviceId(), stage.requestMatcher()));
    }

    private static String hash(long serviceId, @Nullable String requestMatcher) {
        return Hashing.sha256Hex(serviceId + ":" + requestMatcher);
    }
}
