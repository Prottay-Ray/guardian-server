package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.RedisKeys;
import io.github.prottayray.guardian.server.model.KnownFlow;
import io.github.prottayray.guardian.server.model.SdkInstance;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.util.RedisPipelines;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/*
 * Who asked for the configuration lately. Instance IDs change with every start, so old ones are dropped on every
 * write. What is left when a service stops says when and from where it was last connected, until the keys expire.
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class SdkInstanceRepository {

    private static final Duration KEPT = Duration.ofHours(1);
    private static final Duration KEPT_AFTER_LAST = Duration.ofDays(30);

    // A hash with the instances, and a sorted set with the times of their last requests.
    private static final RedisScript<Long> RECORD_SCRIPT = new DefaultRedisScript<>("""
            redis.call('HSET', KEYS[1], ARGV[1], ARGV[2])
            redis.call('ZADD', KEYS[2], ARGV[3], ARGV[1])
            local dropped = redis.call('ZRANGEBYSCORE', KEYS[2], '-inf', ARGV[4])
            local surplus = redis.call('ZCARD', KEYS[2]) - #dropped - ARGV[5]
            if surplus > 0 then
                dropped = redis.call('ZRANGE', KEYS[2], 0, #dropped + surplus - 1)
            end
            for _, id in ipairs(dropped) do
                redis.call('HDEL', KEYS[1], id)
                redis.call('ZREM', KEYS[2], id)
            end
            redis.call('PEXPIRE', KEYS[1], ARGV[6])
            redis.call('PEXPIRE', KEYS[2], ARGV[6])
            return #dropped
            """, Long.class);

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;

    public void record(ServiceEnvironment service, SdkInstance instance) {
        long now = instance.lastSeenAt().toEpochMilli();
        Long dropped = redis.execute(
                RECORD_SCRIPT,
                List.of(key(service), key(service) + ":TIMES"),
                instance.id(),
                jsonMapper.writeValueAsString(instance),
                Long.toString(now),
                Long.toString(now - KEPT.toMillis()),
                Integer.toString(Limits.INSTANCES_PER_SERVICE),
                Long.toString(KEPT_AFTER_LAST.toMillis()));
        log.debug("Recorded instance {} of {} and dropped {}", instance.id(), service, dropped);
    }

    public boolean isKnown(ServiceEnvironment service, String instanceId) {
        return redis.opsForHash().get(key(service), instanceId) != null;
    }

    // The most recent one comes first. It is there even when it was seen long ago.
    public List<SdkInstance> find(ServiceEnvironment service, Instant now) {
        List<SdkInstance> instances = redis.<String, String>opsForHash().values(key(service)).stream()
                .map(json -> jsonMapper.readValue(json, SdkInstance.class))
                .sorted(Comparator.comparing(SdkInstance::lastSeenAt).reversed().thenComparing(SdkInstance::id))
                .toList();
        Instant oldest = now.minus(KEPT);
        long recent = instances.stream()
                .filter(instance -> instance.lastSeenAt().isAfter(oldest))
                .count();
        log.debug("Found {} instances of {}", recent, service);
        return instances.stream().limit(Math.max(recent, 1)).toList();
    }

    // Instances with the same audience share a snapshot, so what it contains is stored once.
    public void recordSnapshot(String snapshotId, List<KnownFlow> flows) {
        redis.opsForValue().set(RedisKeys.SDK_SNAPSHOT + snapshotId, jsonMapper.writeValueAsString(flows), KEPT);
        log.debug("Recorded a snapshot of {} flows", flows.size());
    }

    public Map<String, List<KnownFlow>> findSnapshots(Collection<String> snapshotIds) {
        Map<String, List<KnownFlow>> snapshots = new HashMap<>();
        // One command for each, because in a cluster each snapshot can be on another node.
        List<@Nullable String> found = RedisPipelines.ask(
                redis,
                commands -> snapshotIds.forEach(snapshotId ->
                        commands.stringCommands().get(RedisPipelines.bytes(RedisKeys.SDK_SNAPSHOT + snapshotId))));
        Iterator<@Nullable String> next = found.iterator();
        for (String snapshotId : snapshotIds) {
            String json = next.next();
            if (json != null) {
                snapshots.put(snapshotId, List.of(jsonMapper.readValue(json, KnownFlow[].class)));
            }
        }
        log.debug("Found {} of {} snapshots", snapshots.size(), snapshotIds.size());
        return snapshots;
    }

    // The braces keep both keys on the same node of a cluster.
    static String key(ServiceEnvironment service) {
        return RedisKeys.SDK_INSTANCES + "{" + service.serviceId() + ":" + service.environmentId() + "}";
    }
}
