package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.model.LogoutTokenReader;
import io.github.prottayray.guardian.server.model.SsoLogout;
import io.github.prottayray.guardian.server.properties.AuthProperties;
import io.github.prottayray.guardian.server.repository.SsoLogoutRepository;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

// Ends the sessions of somebody who signed out at the identity provider, or was locked out there.
@Slf4j
@Service
@RequiredArgsConstructor
public class SsoLogoutService {

    private final ObjectProvider<LogoutTokenReader> reader;
    private final SsoLogoutRepository logouts;
    private final AuthProperties properties;
    private final Clock clock;

    public void end(String token) {
        LogoutTokenReader available = reader.getIfAvailable();
        if (available == null) {
            throw new ResourceNotFoundException("Single sign-on");
        }
        SsoLogout logout = read(available, token);
        if (logout.sessionId() == null) {
            logouts.addSubject(logout.subject(), clock.millis(), properties.sessionAbsoluteTimeout());
        } else {
            logouts.addSession(logout.sessionId(), clock.millis(), properties.sessionAbsoluteTimeout());
        }
        log.info(
                "The identity provider ended {}",
                logout.sessionId() == null ? "all sessions of a person" : "a session");
    }

    private static SsoLogout read(LogoutTokenReader reader, String token) {
        try {
            return reader.read(token);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "The logout token is not valid", exception);
        }
    }
}
