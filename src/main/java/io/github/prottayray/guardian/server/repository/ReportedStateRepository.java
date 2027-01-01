package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.model.InstanceState;
import io.github.prottayray.guardian.server.model.SdkInstance;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.util.RedisPipelines;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Repository
@RequiredArgsConstructor
class ReportedStateRepository {

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;

    Map<ServiceEnvironment, Map<String, InstanceState>> findAll(Map<ServiceEnvironment, List<SdkInstance>> connected) {
        List<Map.Entry<ServiceEnvironment, List<SdkInstance>>> asked = connected.entrySet().stream()
                .filter(entry -> !entry.getValue().isEmpty())
                .toList();
        List<@Nullable List<@Nullable String>> answers = RedisPipelines.ask(
                redis,
                commands -> asked.forEach(entry -> commands.stringCommands()
                        .mGet(entry.getValue().stream()
                                .map(instance -> RedisPipelines.bytes(
                                        InstanceStateRepository.key(entry.getKey(), instance.id())))
                                .toArray(byte[][]::new))));
        log.debug("Read what the instances of {} services reported", asked.size());
        // Most instances say the same, so each text is read once.
        Map<String, InstanceState> known = new HashMap<>();
        Iterator<@Nullable List<@Nullable String>> next = answers.iterator();
        return asked.stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> toStates(entry.getValue(), next.next(), known)));
    }

    // The answers are in the order of the instances, and null for one that did not report.
    private Map<String, InstanceState> toStates(
            List<SdkInstance> instances, @Nullable List<@Nullable String> answers, Map<String, InstanceState> known) {
        Map<String, InstanceState> states = new HashMap<>();
        if (answers == null) {
            return states;
        }
        Iterator<@Nullable String> next = answers.iterator();
        for (SdkInstance instance : instances) {
            String json = next.next();
            if (json != null) {
                states.put(
                        instance.id(),
                        known.computeIfAbsent(json, text -> jsonMapper.readValue(text, InstanceState.class)));
            }
        }
        return states;
    }
}
