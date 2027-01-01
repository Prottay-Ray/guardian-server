package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.model.InstanceReports;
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
import org.jspecify.annotations.Nullable;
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
    private final ReportedStateRepository states;

    public InstanceReports find(Collection<ServiceEnvironment> services, Collection<WatchedStage> stages, Instant now) {
        // One command for each flow, because in a cluster each flow can be on another node.
        Collection<List<WatchedStage>> byFlow = stages.stream()
                .distinct()
                .collect(Collectors.groupingBy(WatchedStage::flow))
                .values();
        List<@Nullable Object> answers = RedisPipelines.ask(redis, commands -> {
            services.forEach(
                    service -> commands.hashCommands().hVals(RedisPipelines.bytes(SdkInstanceRepository.key(service))));
            byFlow.forEach(ofFlow -> commands.stringCommands()
                    .mGet(ofFlow.stream()
                            .map(stage -> RedisPipelines.bytes(InstanceStateRepository.key(stage)))
                            .toArray(byte[][]::new)));
        });
        Iterator<@Nullable Object> next = answers.iterator();
        Map<ServiceEnvironment, List<SdkInstance>> connected = new HashMap<>();
        Map<ServiceEnvironment, List<SdkInstance>> gone = new HashMap<>();
        for (ServiceEnvironment service : services) {
            Map<Boolean, List<SdkInstance>> found = toInstances(next.next(), now);
            connected.put(service, found.get(true));
            gone.put(service, found.get(false));
        }
        Map<WatchedStage, Instant> lastRequests = new HashMap<>();
        byFlow.forEach(ofFlow -> lastRequests.putAll(InstanceStateRepository.toTimes(ofFlow, toTexts(next.next()))));
        log.debug("Read the instances of {} services and the requests of {} flows", services.size(), byFlow.size());
        return new InstanceReports(connected, gone, states.findAll(connected), lastRequests);
    }

    // By whether they are connected.
    private Map<Boolean, List<SdkInstance>> toInstances(Object answer, Instant now) {
        return ((Collection<?>) answer)
                .stream()
                        .map(json -> jsonMapper.readValue((String) json, SdkInstance.class))
                        .collect(Collectors.partitioningBy(instance -> instance.isConnected(now)));
    }

    @SuppressWarnings("unchecked") // MGET answers with a list, and the template reads each entry as text.
    private static List<String> toTexts(Object answer) {
        return (List<String>) answer;
    }
}
