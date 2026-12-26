package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.RedisKeys;
import io.github.prottayray.guardian.server.model.FlowEnvironment;
import io.github.prottayray.guardian.server.model.InstanceState;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.util.RedisPipelines;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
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
    public void recordRequests(long environmentId, Map<Long, Set<UUID>> stageKeysByFlow, Instant now) {
        if (stageKeysByFlow.isEmpty()) {
            return;
        }
        byte[] minute = RedisPipelines.bytes(now.truncatedTo(ChronoUnit.MINUTES).toString());
        // Together, because a busy service can have requests in hundreds of flows. The template would send EXPIRE,
        // for which the user of Redis has no right.
        RedisPipelines.ask(redis, commands -> {
            stageKeysByFlow.forEach((flowId, stageKeys) -> {
                byte[] key = RedisPipelines.bytes(key(new FlowEnvironment(flowId, environmentId)));
                commands.hashCommands()
                        .hMSet(
                                key,
                                stageKeys.stream()
                                        .collect(Collectors.toMap(
                                                stage -> RedisPipelines.bytes(stage.toString()), stage -> minute)));
                commands.keyCommands().pExpire(key, REQUESTS_KEPT.toMillis());
            });
        });
        log.debug("Recorded requests to stages of {} flows", stageKeysByFlow.size());
    }

    public Map<UUID, Instant> findLastRequests(long environmentId, long flowId) {
        Map<UUID, Instant> found = redis
                .<String, String>opsForHash()
                .entries(key(new FlowEnvironment(flowId, environmentId)))
                .entrySet()
                .stream()
                .collect(Collectors.toMap(
                        entry -> UUID.fromString(entry.getKey()), entry -> Instant.parse(entry.getValue())));
        log.debug("Found requests to {} stages of flow {}", found.size(), flowId);
        return found;
    }

    // The braces keep the keys of a service on the same node of a cluster, so that they can be read at once.
    static String key(ServiceEnvironment service, String instanceId) {
        return RedisKeys.SDK_INSTANCE_STATE + "{" + service.serviceId() + ":" + service.environmentId() + "}:"
                + instanceId;
    }

    static String key(FlowEnvironment flow) {
        return RedisKeys.SDK_STAGE_REQUESTS + flow.environmentId() + ":" + flow.flowId();
    }
}
