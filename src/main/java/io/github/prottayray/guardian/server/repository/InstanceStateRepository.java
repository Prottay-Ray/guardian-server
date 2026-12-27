package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.RedisKeys;
import io.github.prottayray.guardian.server.model.FlowEnvironment;
import io.github.prottayray.guardian.server.model.InstanceState;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.model.WatchedStage;
import io.github.prottayray.guardian.server.util.RedisPipelines;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.SetCondition;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.types.Expiration;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

// What instances say about themselves, and when a stage last got a request.
@Slf4j
@Repository
@RequiredArgsConstructor
public class InstanceStateRepository {

    // Three reports are missing.
    private static final Duration STATE_KEPT = Duration.ofMinutes(15);
    private static final Duration REQUESTS_KEPT = Duration.ofDays(90);

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;

    public void record(ServiceEnvironment service, String instanceId, InstanceState state) {
        redis.opsForValue().set(key(service, instanceId), jsonMapper.writeValueAsString(state), STATE_KEPT);
        log.debug("Recorded the state of instance {} of {}", instanceId, service);
    }

    public List<InstanceState> find(ServiceEnvironment service, Collection<String> instanceIds) {
        List<String> found = instanceIds.isEmpty()
                ? List.of()
                : Objects.requireNonNull(redis.opsForValue()
                        .multiGet(instanceIds.stream()
                                .map(instanceId -> key(service, instanceId))
                                .toList()));
        List<InstanceState> states = found.stream()
                .filter(Objects::nonNull)
                .map(json -> jsonMapper.readValue(json, InstanceState.class))
                .toList();
        log.debug("Found the state of {} of {} instances of {}", states.size(), instanceIds.size(), service);
        return states;
    }

    // To the minute, so that nobody can tell from it which request it was.
    public void recordRequests(Collection<WatchedStage> stages, Instant now) {
        if (stages.isEmpty()) {
            return;
        }
        byte[] minute = RedisPipelines.bytes(now.truncatedTo(ChronoUnit.MINUTES).toString());
        // Together, because a busy service can have requests in hundreds of flows. Each stage has a key of its own, so
        // that what only an earlier version had disappears.
        RedisPipelines.ask(
                redis,
                commands -> stages.forEach(stage -> commands.stringCommands()
                        .set(
                                RedisPipelines.bytes(key(stage)),
                                minute,
                                SetCondition.upsert(),
                                Expiration.from(REQUESTS_KEPT))));
        log.debug("Recorded requests to {} stages", stages.size());
    }

    // All of them have to be of the same flow and environment.
    public Map<WatchedStage, Instant> findLastRequests(List<WatchedStage> stages) {
        if (stages.isEmpty()) {
            return Map.of();
        }
        Map<WatchedStage, Instant> found = toTimes(
                stages,
                Objects.requireNonNull(redis.opsForValue()
                        .multiGet(stages.stream()
                                .map(InstanceStateRepository::key)
                                .toList())));
        log.debug("Found requests to {} of {} stages", found.size(), stages.size());
        return found;
    }

    // The answers are in the order of the stages, and null for one without a request.
    static Map<WatchedStage, Instant> toTimes(List<WatchedStage> stages, List<String> answers) {
        Map<WatchedStage, Instant> times = new HashMap<>();
        Iterator<String> next = answers.iterator();
        for (WatchedStage stage : stages) {
            String time = next.next();
            if (time != null) {
                times.put(stage, Instant.parse(time));
            }
        }
        return times;
    }

    // The braces keep the keys of a service, or of a flow, on the same node of a cluster, so that they can be read at
    // once.
    static String key(ServiceEnvironment service, String instanceId) {
        return RedisKeys.SDK_INSTANCE_STATE + "{" + service.serviceId() + ":" + service.environmentId() + "}:"
                + instanceId;
    }

    static String key(WatchedStage stage) {
        FlowEnvironment flow = stage.flow();
        return RedisKeys.SDK_LAST_REQUEST + "{" + flow.flowId() + ":" + flow.environmentId() + "}:" + stage.stageKey()
                + ":" + stage.requestHash();
    }
}
