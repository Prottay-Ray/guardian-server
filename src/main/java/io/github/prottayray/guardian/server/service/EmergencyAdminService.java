package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.constant.AdvisoryLocks;
import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.SystemPart;
import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.github.prottayray.guardian.server.mapper.AuditMapper;
import io.github.prottayray.guardian.server.model.UserAccess;
import io.github.prottayray.guardian.server.properties.EmergencyAdminProperties;
import io.github.prottayray.guardian.server.properties.SsoProperties;
import io.github.prottayray.guardian.server.repository.AdvisoryLockRepository;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.util.Passwords;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

// The way back in when the provider is down and nobody knows the password of an emergency account.
@Slf4j
@Service
@RequiredArgsConstructor
public class EmergencyAdminService implements ApplicationRunner {

    private static final String NAME = "Emergency administrator";

    private final EmergencyAdminProperties properties;
    private final SsoProperties sso;
    private final AppUserRepository users;
    private final AdvisoryLockRepository advisoryLocks;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (StringUtils.hasText(properties.email())) {
            advisoryLocks.lockUntilCommit(AdvisoryLocks.EMERGENCY_ADMIN);
            create(properties.email().trim());
        }
        if (sso.enabled() && !users.existsUsableInEmergency()) {
            log.warn("There is no emergency account. Add one, so that somebody can sign in when the provider is down");
        }
    }

    // An existing account stays as it is. Otherwise the variables would set its password at every start.
    private void create(String email) {
        if (users.findByEmail(email).isPresent()) {
            log.warn("The emergency administrator exists already. Remove the variables GUARDIAN_EMERGENCY_ADMIN_*");
            return;
        }
        Passwords.requireStrong(properties.password(), "GUARDIAN_EMERGENCY_ADMIN_PASSWORD");
        AppUser admin = AppUser.activeAdmin(email, NAME, passwordEncoder.encode(properties.password()));
        admin.changeAccess(new UserAccess(UserRole.ADMIN, UserStatus.ACTIVE, true));
        long id = users.save(admin).getId();
        audit.recordBySystem(
                SystemPart.SERVER_START, AuditAction.USER_CREATED, id, Map.of(), AuditMapper.describe(admin));
        log.warn("Created emergency administrator {}. Remove the variables GUARDIAN_EMERGENCY_ADMIN_*", id);
    }
}
