package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.exception.DataFailures;
import io.github.prottayray.guardian.server.model.SettingReadiness;
import io.github.prottayray.guardian.server.model.SettingReference;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.util.Lookup;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

/*
 * Starts each version when all connected instances have it. Every server looks for them, and nothing is lost when one
 * stops. No request of an SDK waits for this.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WaitingVersionService {

    private static final long PAUSE_MILLIS = 2_000;
    // A version that waits for a long time is not in a hurry any more.
    private static final int ROUNDS_FOR_LATE = 5;

    private final FlowSettingRepository settings;
    private final VersionReadinessService readiness;
    private final VersionStartService starts;
    private final MeterService meters;
    private final Clock clock;
    private final AtomicLong rounds = new AtomicLong();

    @Scheduled(fixedDelay = PAUSE_MILLIS)
    public void startAllReady() {
        try {
            List<FlowSetting> waiting = settings.findWaiting();
            // After a query, because instances are only recorded while PostgreSQL works.
            readiness.keepListening();
            Instant now = clock.instant();
            Map<Boolean, List<FlowSetting>> byLate = waiting.stream()
                    .collect(Collectors.partitioningBy(
                            setting -> setting.getStart().isLate(now)));
            meters.setWaiting(
                    Lookup.require(byLate, false).size(),
                    Lookup.require(byLate, true).size());
            startReady(rounds.getAndIncrement() % ROUNDS_FOR_LATE == 0 ? waiting : Lookup.require(byLate, false));
        } catch (DataAccessException | TransactionException exception) {
            log.warn("Could not look for versions to start: {}", DataFailures.describe(exception));
        }
    }

    // Right after a change, so that nobody waits for the next round when all instances have the version already.
    public boolean startReady(long flowId, long environmentId) {
        try {
            return startReady(settings.findByFlowIdAndEnvironmentId(flowId, environmentId).stream()
                    .filter(FlowSetting::isWaiting)
                    .toList());
        } catch (DataAccessException | TransactionException exception) {
            log.warn("Flow {} starts later: {}", flowId, DataFailures.describe(exception));
            return false;
        }
    }

    private boolean startReady(Collection<FlowSetting> waiting) {
        if (waiting.isEmpty()) {
            return false;
        }
        List<FlowSetting> all = settings.findByFlowIdInOrderByEnvironmentIdAscIdAsc(
                waiting.stream().map(FlowSetting::getFlowId).collect(Collectors.toSet()));
        Map<Long, SettingReadiness> found = readiness.find(waiting, all).orElse(Map.of());
        // Counted, so that each one is tried.
        return waiting.stream()
                        .filter(setting -> found.containsKey(setting.getId())
                                && found.get(setting.getId()).isReady())
                        .filter(this::start)
                        .count()
                > 0;
    }

    private boolean start(FlowSetting setting) {
        return starts.startReady(
                new SettingReference(setting.getFlowId(), setting.getEnvironmentId(), setting.getId()),
                setting.getRevision());
    }
}
