package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.service.SignInPolicyService;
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
    private final SignInPolicyService policy;

    @Override
    public UserDetails loadUserByUsername(String email) {
        return users.findByEmail(email.trim())
                .filter(AppUser::isActive)
                .filter(policy::canUsePassword)
                .map(ActiveUserDetailsService::toDetails)
                .orElseThrow(() -> new UsernameNotFoundException("No active user"));
    }

    private static UserDetails toDetails(AppUser user) {
        Caller caller = new Caller(user.getId(), user.getAuthenticationVersion(), user.isAdmin());
        return User.withUsername(caller.toUsername())
                .password(user.getPasswordHash())
                .roles(user.getRole().name())
                .build();
    }
}
