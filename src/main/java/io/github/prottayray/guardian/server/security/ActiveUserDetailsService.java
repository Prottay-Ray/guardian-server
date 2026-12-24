package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ActiveUserDetailsService implements UserDetailsService {

    private final AppUserRepository users;

    @Override
    public UserDetails loadUserByUsername(String email) {
        return users.findByEmail(email.trim())
                .filter(AppUser::isActive)
                .map(ActiveUserDetailsService::toDetails)
                .orElseThrow(() -> new UsernameNotFoundException("No active user"));
    }

    private static UserDetails toDetails(AppUser user) {
        SessionIdentity identity = new SessionIdentity(user.getId(), user.getAuthenticationVersion(), user.isAdmin());
        return User.withUsername(identity.toUsername())
                .password(user.getPasswordHash())
                .roles(user.getRole().name())
                .build();
    }
}
