package io.github.prottayray.guardian.server.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import io.github.prottayray.guardian.server.model.LogoutTokenReader;
import io.github.prottayray.guardian.server.model.SsoLogout;
import io.github.prottayray.guardian.server.properties.AuthProperties;
import io.github.prottayray.guardian.server.repository.SsoLogoutRepository;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

// Keycloak always names a session. Other providers can name only the person.
class SsoLogoutServiceTest {

    @Test
    void whenProviderNamesOnlyPerson_thenAllTheirSessionsEnd() {
        LogoutTokenReader reader = token -> new SsoLogout(false, "asha");
        @SuppressWarnings("unchecked")
        ObjectProvider<LogoutTokenReader> readers = mock(ObjectProvider.class);
        when(readers.getIfAvailable()).thenReturn(reader);
        SsoLogoutRepository logouts = mock(SsoLogoutRepository.class);

        new SsoLogoutService(readers, logouts, mock(AuthProperties.class, RETURNS_DEEP_STUBS), Clock.systemUTC())
                .end("token");

        verify(logouts).addSubject(eq("asha"), anyLong(), any());
        verifyNoMoreInteractions(logouts);
    }
}
