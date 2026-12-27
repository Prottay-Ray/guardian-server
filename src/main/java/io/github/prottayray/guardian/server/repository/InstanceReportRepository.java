package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.model.InstanceReports;
import io.github.prottayray.guardian.server.model.InstanceState;
import io.github.prottayray.guardian.server.model.SdkInstance;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.model.WatchedStage;
import io.github.prottayray.guardian.server.util.RedisPipelines;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/*
 * Reads what the other two repositories store about instances, for many flows at once. It waits for Redis twice: for
 * the instances and the last requests, and for what these instances reported.
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class InstanceReportRepository {

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;

    public InstanceReports find(Collection<ServiceEnvironment> services, Collection<WatchedStage> stages, Instant now) {
        // One command for each flow, because in a cluster each flow can be on another node.
        Collection<List<WatchedStage>> byFlow = stages.stream()
                .distinct()
                .collect(Collectors.groupingBy(WatchedStage::flow))
                .values();
        List<Object> answers = RedisPipelines.ask(redis, commands -> {
            services.forEach(
                    service -> commands.hashCommands().hVals(RedisPipelines.bytes(SdkInstanceRepository.key(service))));
            byFlow.forEach(ofFlow -> commands.stringCommands()
                    .mGet(ofFlow.stream()
                            .map(stage -> RedisPipelines.bytes(InstanceStateRepository.key(stage)))
                            .toArray(byte[][]::new)));
        });
        Iterator<Object> next = answers.iterator();
        Map<ServiceEnvironment, List<SdkInstance>> connected = services.stream()
                .collect(Collectors.toMap(service -> service, service -> toConnected(next.next(), now)));
        Map<WatchedStage, Instant> lastRequests = new HashMap<>();
        byFlow.forEach(ofFlow -> lastRequests.putAll(InstanceStateRepository.toTimes(ofFlow, toTexts(next.next()))));
        log.debug("Read the instances of {} services and the requests of {} flows", services.size(), byFlow.size());
        return new InstanceReports(connected, findStates(connected), lastRequests);
    }

    private Map<ServiceEnvironment, Map<String, InstanceState>> findStates(
            Map<ServiceEnvironment, List<SdkInstance>> connected) {
        List<Map.Entry<ServiceEnvironment, List<SdkInstance>>> asked = connected.entrySet().stream()
                .filter(entry -> !entry.getValue().isEmpty())
                .toList();
        List<List<String>> answers = RedisPipelines.ask(
                redis,
                commands -> asked.forEach(entry -> commands.stringCommands()
                        .mGet(entry.getValue().stream()
                                .map(instance -> RedisPipelines.bytes(
                                        InstanceStateRepository.key(entry.getKey(), instance.id())))
                                .toArray(byte[][]::new))));
        // Most instances say the same, so each text is read once.
        Map<String, InstanceState> known = new HashMap<>();
        Iterator<List<String>> next = answers.iterator();
        return asked.stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> toStates(entry.getValue(), next.next(), known)));
    }

    // The answers are in the order of the instances, and null for one that did not report.
    private Map<String, InstanceState> toStates(
            List<SdkInstance> instances, List<String> answers, Map<String, InstanceState> known) {
        Map<String, InstanceState> states = new HashMap<>();
        Iterator<String> next = answers.iterator();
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

    private List<SdkInstance> toConnected(Object answer, Instant now) {
        return ((Collection<?>) answer)
                .stream()
                        .map(json -> jsonMapper.readValue((String) json, SdkInstance.class))
                        .filter(instance -> instance.isConnected(now))
                        .toList();
    }

    @SuppressWarnings("unchecked") // MGET answers with a list, and the template reads each entry as text.
    private static List<String> toTexts(Object answer) {
        return (List<String>) answer;
    }
}
