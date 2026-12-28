package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.AuditMapper;
import io.github.prottayray.guardian.server.mapper.UserMapper;
import io.github.prottayray.guardian.server.model.AuditChange;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.UserAccess;
import io.github.prottayray.guardian.server.properties.SsoProperties;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.requestdto.CreateUserRequest;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateUserRequest;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.UserResponse;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

    private static final String RESOURCE = "User";

    private final AppUserRepository users;
    private final SessionService sessionService;
    private final UserAccessService accessRules;
    private final SsoProperties sso;
    private final Clock clock;
    private final AuditService audit;

    public CursorPageResponse<UserResponse> list(CursorPageRequest page) {
        List<AppUser> rows = users.findByIdGreaterThanOrderByIdAsc(page.idAfterCursor(), page.fetchLimit());
        log.debug("Listed {} users", rows.size());
        return CursorPageResponse.of(rows, page, AppUser::getId, UserMapper::toResponse);
    }

    public UserResponse get(long id) {
        return users.findById(id)
                .map(UserMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE));
    }

    @Transactional
    public UserResponse create(CreateUserRequest request) {
        accessRules.requireCreatable(request.role(), request.emergency());
        requireEmailAvailable(request.email());
        AppUser invited = AppUser.invited(request.email(), request.displayName(), request.role());
        invited.changeAccess(new UserAccess(request.role(), UserStatus.INVITED, request.emergency()));
        AppUser user = users.save(invited);
        audit.recordChange(AuditAction.USER_CREATED, user.getId(), Map.of(), AuditMapper.describe(user));
        log.info("Invited user {} as {}", user.getId(), user.getRole());
        return UserMapper.toResponse(user);
    }

    @Transactional
    public UserResponse update(long id, UpdateUserRequest request, HttpSession session) {
        // Admin rows are always locked before the target row, so concurrent demotions cannot deadlock.
        List<AppUser> activeAdmins = request.changesAccess()
                ? users.findByRoleAndStatusForUpdate(UserRole.ADMIN, UserStatus.ACTIVE)
                : List.of();
        AppUser user = users.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException(RESOURCE));
        UserAccess wanted = accessRules.resolve(user, request);
        String email = Objects.requireNonNullElse(request.email(), user.getEmail());
        boolean changesEmail = !email.equals(user.getEmail());
        if (changesEmail || !wanted.equals(user.getAccess())) {
            sessionService.requireRecentAuthentication(session);
        }
        accessRules.requireAllowed(user, wanted, activeAdmins);
        if (changesEmail) {
            requireEmailChangeable(user, email);
        }
        Map<String, String> before = describeWithEmail(user);
        user.changeAccess(wanted);
        user.changeProfile(email, Objects.requireNonNullElse(request.displayName(), user.getDisplayName()));
        audit.recordChange(AuditAction.USER_UPDATED, id, before, describeWithEmail(user));
        log.info("Updated user {}: role {}, status {}", id, wanted.role(), wanted.status());
        return UserMapper.toResponse(users.saveAndFlush(user));
    }

    private void requireEmailChangeable(AppUser user, String email) {
        if (user.isLinked()) {
            throw new ApiException(
                    ErrorCode.CONFLICT,
                    "This account is linked to the identity provider, and its email address follows the one there");
        }
        if (!email.equalsIgnoreCase(user.getEmail())) {
            requireEmailAvailable(email);
        }
    }

    // The log only says that the address changed, see AuditChange.
    private static Map<String, String> describeWithEmail(AppUser user) {
        Map<String, String> fields = new HashMap<>(AuditMapper.describe(user));
        fields.put(AuditChange.EMAIL, user.getEmail());
        return fields;
    }

    @Transactional
    public void recordLogin(long id) {
        boolean isEmergency =
                sso.enabled() && users.findById(id).filter(AppUser::isEmergency).isPresent();
        users.recordLogin(id, clock.instant());
        audit.record(AuditEntry.of(isEmergency ? AuditAction.EMERGENCY_SIGNED_IN : AuditAction.SIGNED_IN, id));
        log.info("User {} logged in", id);
    }

    private void requireEmailAvailable(String email) {
        if (users.findByEmail(email).isPresent()) {
            throw new ApiException(ErrorCode.CONFLICT, "The email is already in use");
        }
    }
}
