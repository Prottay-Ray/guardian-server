package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.SdkRejection;
import io.github.prottayray.guardian.server.enums.SignInResult;
import io.github.prottayray.guardian.server.util.Lookup;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/*
 * Counts what the libraries do not know about. A label only takes values that are listed here, never an ID, a name or
 * an address: each value costs memory in every system that collects the metrics.
 */
@Slf4j
@Service
public class MeterService {

    private static final Map<Boolean, String> SENT = Map.of(true, "sent", false, "failed");
    private static final Map<Boolean, String> SUCCEEDED = Map.of(true, "succeeded", false, "refused");

    private final Map<SignInResult, Counter> signIns;
    private final Map<SdkRejection, Counter> sdkRejections;
    private final Map<Boolean, Counter> emails;
    private final Map<Boolean, Counter> agentCalls;
    private final Counter overloads;
    private final Counter withoutRedis;
    private final AtomicInteger waiting = new AtomicInteger();
    private final AtomicInteger late = new AtomicInteger();

    // Creates all counters at once, because one that appears with its first event hides this event from every rate.
    public MeterService(MeterRegistry meters) {
        signIns = create(meters, "guardian.sign.ins", "Attempts to sign in to the console", names(SignInResult.class));
        sdkRejections = create(
                meters,
                "guardian.sdk.rejections",
                "Requests of SDKs that failed authentication",
                names(SdkRejection.class));
        emails = create(meters, "guardian.emails", "Emails that the mail server accepted, or not", SENT);
        agentCalls = create(meters, "guardian.agent.calls", "Tools that coding agents called", SUCCEEDED);
        overloads = Counter.builder("guardian.sdk.overload")
                .description("Requests of SDKs that were refused because they had waited too long")
                .register(meters);
        withoutRedis = Counter.builder("guardian.sdk.without.redis")
                .description("Requests of SDKs that were answered although Redis did not work")
                .register(meters);
        waitingGauge(meters, waiting, false);
        waitingGauge(meters, late, true);
        log.debug("Created the counters");
    }

    public void countSignIn(SignInResult result) {
        Lookup.require(signIns, result).increment();
    }

    public void countSdkRejection(SdkRejection reason) {
        Lookup.require(sdkRejections, reason).increment();
    }

    public void countOverload() {
        overloads.increment();
    }

    public void countWithoutRedis() {
        withoutRedis.increment();
    }

    public void countEmail(boolean sent) {
        Lookup.require(emails, sent).increment();
    }

    public void countAgentCall(boolean succeeded) {
        Lookup.require(agentCalls, succeeded).increment();
    }

    // Every server says the same number, because all of them look at all settings.
    public void setWaiting(int recent, int tooLong) {
        waiting.set(recent);
        late.set(tooLong);
    }

    private static void waitingGauge(MeterRegistry meters, AtomicInteger value, boolean late) {
        Gauge.builder("guardian.versions.waiting", value, AtomicInteger::get)
                .description("Published versions that wait until all connected instances have them")
                .tag("late", Boolean.toString(late))
                .register(meters);
    }

    private static <T> Map<T, Counter> create(
            MeterRegistry meters, String name, String description, Map<T, String> labels) {
        return labels.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        label -> Counter.builder(name)
                                .description(description)
                                .tag(name.endsWith("rejections") ? "reason" : "result", label.getValue())
                                .register(meters)));
    }

    private static <T extends Enum<T>> Map<T, String> names(Class<T> type) {
        return Stream.of(type.getEnumConstants())
                .collect(Collectors.toMap(
                        Function.identity(), value -> value.name().toLowerCase(Locale.ROOT)));
    }
}
