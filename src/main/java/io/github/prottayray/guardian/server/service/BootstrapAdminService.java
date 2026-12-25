package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.constant.AdvisoryLocks;
import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.mapper.AuditMapper;
import io.github.prottayray.guardian.server.properties.BootstrapAdminProperties;
import io.github.prottayray.guardian.server.repository.AdvisoryLockRepository;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class BootstrapAdminService implements ApplicationRunner {

    private final BootstrapAdminProperties properties;
    private final AppUserRepository users;
    private final AdvisoryLockRepository advisoryLocks;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        advisoryLocks.lockUntilCommit(AdvisoryLocks.BOOTSTRAP_ADMIN);
        if (users.count() > 0) {
            log.debug("Users exist, so no bootstrap administrator is needed");
            return;
        }
        if (!StringUtils.hasText(properties.email())) {
            log.warn("No users exist and no bootstrap administrator is configured, so nobody can sign in");
            return;
        }
        requireStrongPassword(properties.password());
        AppUser admin = users.save(AppUser.activeAdmin(
                properties.email().trim(), properties.displayName(), passwordEncoder.encode(properties.password())));
        audit.recordChange(AuditAction.USER_CREATED, admin.getId(), Map.of(), AuditMapper.describe(admin));
        log.info("Created bootstrap administrator {}", admin.getId());
    }

    private static void requireStrongPassword(String password) {
        if (password == null || password.length() < Limits.MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("The bootstrap administrator password must have at least "
                    + Limits.MIN_PASSWORD_LENGTH + " characters");
        }
    }
}
