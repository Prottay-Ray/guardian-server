package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.SdkRejection;
import io.github.prottayray.guardian.server.enums.SignInResult;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import java.util.Locale;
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

    private final MeterRegistry meters;
    private final Counter overloads;

    public MeterService(MeterRegistry meters) {
        this.meters = meters;
        this.overloads = Counter.builder("guardian.sdk.overload")
                .description("Requests of SDKs that were refused because they had waited too long")
                .register(meters);
    }

    // A counter that appears with its first event hides this event from every rate.
    @PostConstruct
    void createCounters() {
        Stream.of(SignInResult.values()).forEach(this::signIns);
        Stream.of(SdkRejection.values()).forEach(this::sdkRejections);
        Stream.of(true, false).forEach(this::emails);
        Stream.of(true, false).forEach(this::agentCalls);
        log.debug("Created the counters");
    }

    public void countSignIn(SignInResult result) {
        signIns(result).increment();
    }

    public void countSdkRejection(SdkRejection reason) {
        sdkRejections(reason).increment();
    }

    public void countOverload() {
        overloads.increment();
    }

    public void countEmail(boolean sent) {
        emails(sent).increment();
    }

    public void countAgentCall(boolean succeeded) {
        agentCalls(succeeded).increment();
    }

    private Counter signIns(SignInResult result) {
        return Counter.builder("guardian.sign.ins")
                .description("Attempts to sign in to the console")
                .tag("result", result.name().toLowerCase(Locale.ROOT))
                .register(meters);
    }

    private Counter sdkRejections(SdkRejection reason) {
        return Counter.builder("guardian.sdk.rejections")
                .description("Requests of SDKs that failed authentication")
                .tag("reason", reason.name().toLowerCase(Locale.ROOT))
                .register(meters);
    }

    private Counter emails(boolean sent) {
        return Counter.builder("guardian.emails")
                .description("Emails that the mail server accepted, or not")
                .tag("result", sent ? "sent" : "failed")
                .register(meters);
    }

    private Counter agentCalls(boolean succeeded) {
        return Counter.builder("guardian.agent.calls")
                .description("Tools that coding agents called")
                .tag("result", succeeded ? "succeeded" : "refused")
                .register(meters);
    }
}
