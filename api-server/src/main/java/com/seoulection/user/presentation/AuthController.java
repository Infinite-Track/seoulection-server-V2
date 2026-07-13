package com.seoulection.user.presentation;

import com.seoulection.common.ApiResponse;
import com.seoulection.user.application.AuthService;
import com.seoulection.user.application.UserService;
import com.seoulection.user.application.dto.command.LoginCommand;
import com.seoulection.user.application.dto.command.SignUpCommand;
import com.seoulection.user.application.dto.result.UserResult;
import com.seoulection.user.presentation.dto.request.LoginRequest;
import com.seoulection.user.presentation.dto.request.SignUpRequest;
import com.seoulection.user.presentation.dto.response.LoginResponse;
import com.seoulection.user.presentation.dto.response.UserResponse;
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

    private final UserService userService;
    private final AuthService authService;

    @PostMapping("/signup")
    public UserResponse signup(@Valid @RequestBody SignUpRequest request) {
        UserResult user = userService.signUp(
                new SignUpCommand(request.email(), request.password(), request.nickname()));
        return ApiResponse.bare(UserResponse.from(user));
    }

    /**
     * 로그인 → 액세스·리프레시 토큰 발급.
     *
     * <p>세션을 만들지 않는다. 로그인 상태는 클라이언트가 든 토큰에만 있다.
     */
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.bare(LoginResponse.from(
                authService.login(new LoginCommand(request.email(), request.password()))));
    }
}
