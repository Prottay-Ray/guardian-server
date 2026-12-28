package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.requestdto.CreateUserRequest;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateUserRequest;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.InvitedUserResponse;
import io.github.prottayray.guardian.server.responsedto.PasswordLinkResponse;
import io.github.prottayray.guardian.server.responsedto.UserResponse;
import io.github.prottayray.guardian.server.security.AdminOnly;
import io.github.prottayray.guardian.server.security.RequiresRecentAuthentication;
import io.github.prottayray.guardian.server.service.PasswordLinkDeliveryService;
import io.github.prottayray.guardian.server.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Users", description = "Accounts of people, for administrators")
@RestController
@RequestMapping(ApiPaths.USERS)
@AdminOnly
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final PasswordLinkDeliveryService deliveryService;

    @GetMapping
    @Operation(operationId = "listUsers", summary = "List all users")
    @ApiErrors(ErrorCode.INVALID_CURSOR)
    CursorPageResponse<UserResponse> list(@ParameterObject @Valid CursorPageRequest page) {
        return userService.list(page);
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getUser", summary = "Get a user")
    UserResponse get(@PathVariable long id) {
        return userService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            operationId = "inviteUser",
            summary = "Add a user",
            description = "When email is set up, the user gets a link to set the password. With single sign-on, "
                    + "only an emergency account gets one. "
                    + "Then, or to add an administrator, the caller must have confirmed the password recently.")
    @ApiErrors({ErrorCode.REAUTHENTICATION_REQUIRED, ErrorCode.ROLES_MANAGED})
    InvitedUserResponse create(HttpSession session, @Valid @RequestBody CreateUserRequest request) {
        return deliveryService.invite(request, session);
    }

    @PatchMapping("/{id}")
    @Operation(
            operationId = "updateUser",
            summary = "Change the name, email address, role or status of a user",
            description =
                    "A change of email address, role or status needs a recently confirmed password. It ends the "
                            + "sessions, agent tokens and password links of the user. The password stays. "
                            + "The address of a linked account follows the identity provider, so it is refused with `CONFLICT`.")
    @ApiErrors({
        ErrorCode.REAUTHENTICATION_REQUIRED,
        ErrorCode.LAST_ADMIN,
        ErrorCode.LAST_EMERGENCY_ACCOUNT,
        ErrorCode.ROLES_MANAGED,
        ErrorCode.CONFLICT
    })
    UserResponse update(@PathVariable long id, HttpSession session, @Valid @RequestBody UpdateUserRequest request) {
        return userService.update(id, request, session);
    }

    @PostMapping("/{id}/password-link")
    @RequiresRecentAuthentication
    @Operation(
            operationId = "createPasswordLink",
            summary = "Create a link with which a user sets a password",
            description =
                    "Earlier links of the user stop working. The link is sent by email, or returned when email is not set up.")
    @ApiErrors(ErrorCode.SSO_ENABLED)
    PasswordLinkResponse createPasswordLink(@PathVariable long id) {
        return deliveryService.sendLink(id);
    }
}
