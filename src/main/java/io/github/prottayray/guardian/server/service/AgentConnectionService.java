package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.model.AgentClient;
import io.github.prottayray.guardian.server.model.AgentCode;
import io.github.prottayray.guardian.server.model.AgentConsent;
import io.github.prottayray.guardian.server.model.AgentSignIn;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.properties.GuardianProperties;
import io.github.prottayray.guardian.server.properties.McpProperties;
import io.github.prottayray.guardian.server.repository.AgentSignInRepository;
import io.github.prottayray.guardian.server.requestdto.CreateAgentTokenRequest;
import io.github.prottayray.guardian.server.responsedto.AgentConnectionAnswerResponse;
import io.github.prottayray.guardian.server.responsedto.AgentConnectionResponse;
import io.github.prottayray.guardian.server.util.Base64Url;
import io.github.prottayray.guardian.server.util.SecureRandomBytes;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

// A program asks a person to let it act for them, and the person answers in the console.
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentConnectionService {

    private static final Duration TIME_TO_ANSWER = Duration.ofMinutes(10);
    // The program is waiting, so it uses the code at once.
    private static final Duration CODE_VALIDITY = Duration.ofMinutes(1);
    // Longer than it is valid, because a code that comes twice may be stolen.
    private static final Duration CODE_MEMORY = Duration.ofMinutes(10);
    private static final int CODE_BYTES = 32;

    private final AgentSignInRepository signIns;
    private final AccessService access;
    private final GuardianProperties guardian;
    private final McpProperties mcp;
    private final Clock clock;

    public void ask(String id, AgentSignIn signIn) {
        signIns.addRequest(id, signIn, TIME_TO_ANSWER);
        log.info("A coding agent asks to connect");
    }

    public AgentConnectionResponse describe(String id) {
        AgentSignIn signIn = find(id);
        log.debug("Showed what a coding agent asks for");
        return new AgentConnectionResponse(
                signIn.client().name(),
                signIn.client().host(),
                URI.create(signIn.redirectUri()).getHost(),
                AgentClient.isOnOwnComputer(signIn.redirectUri()),
                signIn.readOnly(),
                clock.instant().plus(signIns.timeLeft(id)));
    }

    public AgentConnectionAnswerResponse approve(String id, CreateAgentTokenRequest request, Caller caller) {
        caller.requirePerson();
        AgentSignIn signIn = find(id);
        if (request.projectIds() != null) {
            request.projectIds().forEach(project -> access.requireProject(project, AccessLevel.VIEWER, caller));
        }
        String code = Base64Url.encode(SecureRandomBytes.generate(CODE_BYTES));
        AgentConsent consent = new AgentConsent(
                signIn,
                caller.userId(),
                caller.authenticationVersion(),
                request.name(),
                request.lifetime().toMillis(),
                request.projectIds(),
                signIn.readOnly() || request.readOnly(),
                clock.instant().plus(CODE_VALIDITY).toEpochMilli());
        finish(id);
        signIns.addCode(code, consent, CODE_MEMORY);
        log.info("User {} lets a coding agent connect", caller.userId());
        return answer(signIn, "code", code);
    }

    public AgentConnectionAnswerResponse deny(String id, Caller caller) {
        caller.requirePerson();
        AgentSignIn signIn = find(id);
        finish(id);
        log.info("User {} does not let a coding agent connect", caller.userId());
        return answer(signIn, "error", "access_denied");
    }

    // Also one that was used, for as long as somebody could try it again.
    public Optional<AgentCode> findCode(String code) {
        log.debug("Looking for what belongs to a code");
        return signIns.findCode(code);
    }

    private AgentSignIn find(String id) {
        return signIns.findRequest(id).orElseThrow(AgentConnectionService::notFound);
    }

    // Two answers at the same time must not both count.
    private void finish(String id) {
        if (!signIns.removeRequest(id)) {
            throw notFound();
        }
    }

    // With the issuer, a program that talks to several servers knows which one answered (RFC 9207).
    private AgentConnectionAnswerResponse answer(AgentSignIn signIn, String name, String value) {
        UriComponentsBuilder address = UriComponentsBuilder.fromUriString(signIn.redirectUri())
                .queryParam(name, value)
                .queryParam("iss", "{issuer}");
        if (signIn.state() != null) {
            address.queryParam("state", "{state}");
        }
        String issuer = mcp.addressBelow(guardian.consoleUrl());
        return new AgentConnectionAnswerResponse(
                address.encode().build(issuer, signIn.state()).toString());
    }

    private static ResourceNotFoundException notFound() {
        return new ResourceNotFoundException("Request of a coding agent");
    }
}
