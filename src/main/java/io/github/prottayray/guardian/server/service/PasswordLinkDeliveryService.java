package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.PasswordLinkDelivery;
import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.PasswordLinkMapper;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.AuditOrigin;
import io.github.prottayray.guardian.server.model.PasswordLink;
import io.github.prottayray.guardian.server.properties.SsoProperties;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.requestdto.CreateUserRequest;
import io.github.prottayray.guardian.server.responsedto.InvitedUserResponse;
import io.github.prottayray.guardian.server.responsedto.PasswordLinkResponse;
import io.github.prottayray.guardian.server.responsedto.UserResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// No transaction spans these methods, because sending an email can take several seconds.
@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordLinkDeliveryService {

    private final UserService userService;
    private final SessionService sessionService;
    private final AppUserRepository users;
    private final PasswordLinkService links;
    private final PasswordEmailService passwordEmails;
    private final EmailService emails;
    private final SignInPolicyService policy;
    private final SsoProperties sso;
    private final AuditService audit;

    /*
     * Adding an administrator needs a recent sign-in. So does adding anyone with email, because that sends out a
     * working link. With single sign-on nobody needs one, except for an emergency account.
     */
    public InvitedUserResponse invite(CreateUserRequest request, HttpSession session) {
        boolean sendsLink = emails.isEnabled() && (!sso.enabled() || request.emergency());
        if (sendsLink || request.role() == UserRole.ADMIN) {
            sessionService.requireRecentAuthentication(session);
        }
        UserResponse user = userService.create(request);
        return new InvitedUserResponse(user, sendsLink ? sendLink(user.id()) : null);
    }

    public PasswordLinkResponse sendLink(long userId) {
        AppUser user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User"));
        if (user.getStatus() == UserStatus.INACTIVE) {
            throw new ApiException(ErrorCode.CONFLICT, "An inactive user cannot receive a password link");
        }
        policy.requirePasswordChange(user);
        audit.recordSeparately(AuditEntry.of(AuditAction.PASSWORD_LINK_CREATED, userId), AuditOrigin.current());
        if (!emails.isEnabled()) {
            return PasswordLinkMapper.toResponse(links.issue(user), PasswordLinkDelivery.EMAIL_DISABLED);
        }
        PasswordLink link = links.issueWithCode(user);
        if (passwordEmails.send(user, link)) {
            return PasswordLinkMapper.toResponse(link, PasswordLinkDelivery.EMAILED);
        }
        log.warn("The administrator has to pass on the password link of user {}", userId);
        return PasswordLinkMapper.toResponse(links.issue(user), PasswordLinkDelivery.EMAIL_FAILED);
    }
}
