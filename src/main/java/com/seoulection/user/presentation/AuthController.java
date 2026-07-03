package com.seoulection.user.presentation;

import com.seoulection.common.ApiResponse;
import com.seoulection.user.application.UserService;
import com.seoulection.user.application.dto.command.LoginCommand;
import com.seoulection.user.application.dto.command.SignUpCommand;
import com.seoulection.user.application.dto.result.UserResult;
import com.seoulection.user.presentation.dto.request.LoginRequest;
import com.seoulection.user.presentation.dto.request.SignUpRequest;
import com.seoulection.user.presentation.dto.response.UserResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private static final String SESSION_USER_ID = "userId";

    private final UserService userService;

    @PostMapping("/signup")
    public UserResponse signup(@Valid @RequestBody SignUpRequest request) {
        UserResult user = userService.signUp(
                new SignUpCommand(request.email(), request.password(), request.nickname()));
        return ApiResponse.bare(UserResponse.from(user));
    }

    @PostMapping("/login")
    public UserResponse login(@Valid @RequestBody LoginRequest request, HttpSession session) {
        UserResult user = userService.login(new LoginCommand(request.email(), request.password()));
        session.setAttribute(SESSION_USER_ID, user.id());
        return ApiResponse.bare(UserResponse.from(user));
    }

    @PostMapping("/logout")
    public void logout(HttpSession session) {
        session.invalidate();
    }
}
