package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.requestdto.CreateUserRequest;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateUserRequest;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.InvitedUserResponse;
import io.github.prottayray.guardian.server.responsedto.UserResponse;
import io.github.prottayray.guardian.server.security.AdminOnly;
import io.github.prottayray.guardian.server.service.PasswordLinkDeliveryService;
import io.github.prottayray.guardian.server.service.UserService;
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

@RestController
@RequestMapping(ApiPaths.USERS)
@AdminOnly
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final PasswordLinkDeliveryService deliveryService;

    @GetMapping
    CursorPageResponse<UserResponse> list(@ParameterObject @Valid CursorPageRequest page) {
        return userService.list(page);
    }

    @GetMapping("/{id}")
    UserResponse get(@PathVariable long id) {
        return userService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    InvitedUserResponse create(HttpSession session, @Valid @RequestBody CreateUserRequest request) {
        return deliveryService.invite(request, session);
    }

    @PatchMapping("/{id}")
    UserResponse update(@PathVariable long id, HttpSession session, @Valid @RequestBody UpdateUserRequest request) {
        return userService.update(id, request, session);
    }
}
