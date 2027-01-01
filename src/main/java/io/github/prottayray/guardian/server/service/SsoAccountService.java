package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.entity.ProviderLink;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.SsoProblem;
import io.github.prottayray.guardian.server.enums.SystemPart;
import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.github.prottayray.guardian.server.exception.SsoException;
import io.github.prottayray.guardian.server.mapper.AuditMapper;
import io.github.prottayray.guardian.server.model.AuditChange;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.SsoIdentity;
import io.github.prottayray.guardian.server.model.UserAccess;
import io.github.prottayray.guardian.server.properties.SsoProperties;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.repository.LinkedUserRepository;
import io.github.prottayray.guardian.server.util.Texts;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class SsoAccountService {

    private final AppUserRepository users;
    private final LinkedUserRepository linkedUsers;
    private final SsoProperties sso;
    private final SignInPolicyService policy;
    private final AuditService audit;
    private final Clock clock;

    @Transactional
    public Caller signIn(SsoIdentity identity, @Nullable Long confirmedUserId) {
        AppUser user = linkedUsers
                .findBySubjectForUpdate(identity.issuer(), identity.subject())
                .orElseGet(() -> link(identity));
        if (!user.isActive()) {
            throw new SsoException(SsoProblem.ACCOUNT_INACTIVE);
        }
        if (confirmedUserId != null && !confirmedUserId.equals(user.getId())) {
            throw new SsoException(SsoProblem.OTHER_PERSON);
        }
        applyRole(user, identity);
        long id = users.saveAndFlush(user).getId();
        followEmail(user, identity);
        users.recordLogin(id, clock.instant());
        if (confirmedUserId == null) {
            audit.recordByUser(AuditAction.SIGNED_IN, id);
        }
        log.info("User {} signed in with single sign-on", id);
        return new Caller(id, user.getAuthenticationVersion(), user.isAdmin());
    }

    private AppUser link(SsoIdentity identity) {
        String email = findTrustedEmail(identity).orElseThrow(() -> new SsoException(SsoProblem.EMAIL_NOT_VERIFIED));
        return linkedUsers
                .findByEmailForUpdate(email)
                .map(user -> linkExisting(user, identity))
                .orElseGet(() -> create(identity, email));
    }

    private Optional<String> findTrustedEmail(SsoIdentity identity) {
        return Optional.ofNullable(identity.email())
                .filter(StringUtils::hasText)
                .filter(email -> email.length() <= Limits.EMAIL_LENGTH)
                .filter(email -> identity.emailVerified() || sso.trustEmails());
    }

    private AppUser linkExisting(AppUser user, SsoIdentity identity) {
        requireLinkable(user, identity);
        user.linkTo(new ProviderLink(identity.issuer(), identity.subject()));
        audit.recordByUser(AuditAction.USER_LINKED, user.getId());
        log.info("Linked user {} to the identity provider", user.getId());
        return user;
    }

    private void requireLinkable(AppUser user, SsoIdentity identity) {
        if (user.getStatus() == UserStatus.INACTIVE) {
            throw new SsoException(SsoProblem.ACCOUNT_INACTIVE);
        }
        if (user.isEmergency()) {
            throw new SsoException(SsoProblem.EMERGENCY_ACCOUNT);
        }
        if (belongsToSomebodyElse(user, identity)) {
            throw new SsoException(SsoProblem.ACCOUNT_IN_USE);
        }
        if (policy.isOnlyWayIn(user)) {
            throw new SsoException(SsoProblem.EMERGENCY_ACCOUNT_NEEDED);
        }
    }

    // A link to a provider that is no longer in use does not count.
    private static boolean belongsToSomebodyElse(AppUser user, SsoIdentity identity) {
        ProviderLink link = user.getLink();
        return link != null && identity.issuer().equals(link.getIssuer());
    }

    private AppUser create(SsoIdentity identity, String email) {
        if (!sso.createAccounts()) {
            throw new SsoException(SsoProblem.ACCOUNT_UNKNOWN);
        }
        String name = Objects.requireNonNullElse(Texts.blankToNull(identity.name()), email)
                .trim();
        AppUser user = users.save(AppUser.linked(
                email,
                name.substring(0, Math.min(name.length(), Limits.NAME_LENGTH)),
                new ProviderLink(identity.issuer(), identity.subject())));
        audit.recordBySystem(
                SystemPart.IDENTITY_PROVIDER,
                AuditAction.USER_CREATED,
                user.getId(),
                Map.of(),
                AuditMapper.describe(user));
        log.info("Created user {} at the first sign-in", user.getId());
        return user;
    }

    private void applyRole(AppUser user, SsoIdentity identity) {
        if (!sso.managesRoles()) {
            return;
        }
        UserRole role = identity.groups().contains(sso.adminGroup()) ? UserRole.ADMIN : UserRole.MEMBER;
        if (role != user.getRole()) {
            Map<String, String> before = AuditMapper.describe(user);
            user.changeAccess(new UserAccess(role, user.getStatus(), false));
            audit.recordBySystem(
                    SystemPart.IDENTITY_PROVIDER,
                    AuditAction.USER_UPDATED,
                    user.getId(),
                    before,
                    AuditMapper.describe(user));
            log.info("The identity provider made user {} {}", user.getId(), role);
        }
    }

    // Frees the old address, so that the next person who gets it can have an account.
    private void followEmail(AppUser user, SsoIdentity identity) {
        String email = findTrustedEmail(identity).orElse(null);
        if (email != null
                && !email.equalsIgnoreCase(user.getEmail())
                && users.findByEmail(email).isEmpty()) {
            linkedUsers.changeEmail(user.getId(), email);
            audit.recordBySystem(
                    SystemPart.IDENTITY_PROVIDER,
                    AuditAction.USER_UPDATED,
                    user.getId(),
                    Map.of(AuditChange.EMAIL, user.getEmail()),
                    Map.of(AuditChange.EMAIL, email));
            log.info("The identity provider changed the email address of user {}", user.getId());
        }
    }
}
