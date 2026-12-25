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
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.requestdto.CreateUserRequest;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateUserRequest;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.UserResponse;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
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
        requireEmailAvailable(request.email());
        AppUser user = users.save(AppUser.invited(request.email(), request.displayName(), request.role()));
        audit.recordChange(AuditAction.USER_CREATED, user.getId(), Map.of(), AuditMapper.describe(user));
        log.info("Invited user {} as {}", user.getId(), user.getRole());
        return UserMapper.toResponse(user);
    }

    @Transactional
    public UserResponse update(long id, UpdateUserRequest request, HttpSession session) {
        if (request.status() == UserStatus.INVITED) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "Status can only be set to ACTIVE or INACTIVE");
        }
        // Admin rows are always locked before the target row, so concurrent demotions cannot deadlock.
        List<AppUser> activeAdmins = request.changesAccess()
                ? users.findByRoleAndStatusForUpdate(UserRole.ADMIN, UserStatus.ACTIVE)
                : List.of();
        AppUser user = users.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException(RESOURCE));
        UserRole role = Objects.requireNonNullElse(request.role(), user.getRole());
        UserStatus status = resolveStatus(user, request.status());
        if (role != user.getRole() || status != user.getStatus()) {
            sessionService.requireRecentAuthentication(session);
        }
        boolean staysActiveAdmin = role == UserRole.ADMIN && status == UserStatus.ACTIVE;
        if (!staysActiveAdmin && activeAdmins.equals(List.of(user))) {
            throw new ApiException(
                    ErrorCode.LAST_ADMIN, "The last active administrator cannot be demoted or deactivated");
        }
        Map<String, String> before = AuditMapper.describe(user);
        user.changeAccess(role, status);
        Optional.ofNullable(request.displayName()).ifPresent(user::rename);
        audit.recordChange(AuditAction.USER_UPDATED, id, before, AuditMapper.describe(user));
        log.info("Updated user {}: role {}, status {}", id, role, status);
        return UserMapper.toResponse(users.saveAndFlush(user));
    }

    @Transactional
    public void recordLogin(long id) {
        users.recordLogin(id, clock.instant());
        audit.record(AuditEntry.of(AuditAction.SIGNED_IN, id));
        log.info("User {} logged in", id);
    }

    // Reactivating someone who never set a password returns them to INVITED.
    private static UserStatus resolveStatus(AppUser user, UserStatus requested) {
        if (requested == null) {
            return user.getStatus();
        }
        return requested == UserStatus.ACTIVE && !user.hasPassword() ? UserStatus.INVITED : requested;
    }

    private void requireEmailAvailable(String email) {
        if (users.findByEmail(email).isPresent()) {
            throw new ApiException(ErrorCode.CONFLICT, "The email is already in use");
        }
    }
}
