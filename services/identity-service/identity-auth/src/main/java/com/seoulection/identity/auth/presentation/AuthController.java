package com.seoulection.identity.auth.presentation;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.identity.auth.application.AuthService;
import com.seoulection.identity.auth.application.UserService;
import com.seoulection.identity.auth.application.dto.command.LoginCommand;
import com.seoulection.identity.auth.application.dto.command.SignUpCommand;
import com.seoulection.identity.auth.application.dto.command.SocialLoginCommand;
import com.seoulection.identity.auth.application.dto.result.UserResult;
import com.seoulection.identity.auth.presentation.dto.request.GoogleLoginRequest;
import com.seoulection.identity.auth.presentation.dto.request.LoginRequest;
import com.seoulection.identity.auth.presentation.dto.request.LogoutRequest;
import com.seoulection.identity.auth.presentation.dto.request.RefreshRequest;
import com.seoulection.identity.auth.presentation.dto.request.SignUpRequest;
import com.seoulection.identity.auth.presentation.dto.response.LoginResponse;
import com.seoulection.identity.auth.presentation.dto.response.TokenResponse;
import com.seoulection.identity.auth.presentation.dto.response.UserResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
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
                new SignUpCommand(request.email(), request.password(), request.nickname(),
                        request.ageOver14(), request.birthYear()));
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

    /**
     * 구글 로그인 — 프론트가 구글에서 받은 <b>ID 토큰</b>을 보내면 우리 토큰 쌍으로 바꿔 준다.
     *
     * <p><b>가입과 로그인이 한 경로다.</b> 처음 들어온 사람인지 이미 계정이 있는지를 클라이언트가
     * 구분하려면 "이 이메일이 가입돼 있나"를 묻는 엔드포인트가 필요한데, 그건 계정 열거 경로를 여는 것이다.
     * 그래서 만 14세 확인·출생연도를 <b>항상</b> 받고, 신규 가입일 때만 쓴다.
     *
     * <p>응답은 {@code /auth/login}과 <b>같은 형태</b>다 — 클라이언트가 로그인 수단에 따라
     * 다른 파서를 쓰지 않아도 된다.
     */
    @PostMapping("/google")
    public LoginResponse google(@Valid @RequestBody GoogleLoginRequest request) {
        SocialLoginCommand command = new SocialLoginCommand(
                request.idToken(), request.ageOver14(), request.birthYear());
        return ApiResponse.bare(LoginResponse.from(authService.loginWithGoogle(command)));
    }

    /**
     * 액세스 토큰 갱신 — 리프레시 토큰을 새 토큰 쌍으로 교환한다(회전).
     *
     * <p><b>공개 엔드포인트다.</b> 액세스 토큰이 만료된 상태에서 부르는 것이므로 인증을 요구할 수 없다.
     * 인증은 리프레시 토큰이 저장소에 있는가로 대신한다.
     */
    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return ApiResponse.bare(TokenResponse.from(authService.refresh(request.refreshToken())));
    }

    /**
     * 로그아웃 — 리프레시를 지우고 이 요청에 쓰인 액세스 토큰을 즉시 무효화한다.
     *
     * <p><b>보호 엔드포인트다.</b> 블랙리스트에 올릴 대상이 {@code Authorization} 헤더로 온 바로 그 토큰이므로,
     * 인증을 통과해야만 "어느 토큰을 죽일지" 알 수 있다.
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody LogoutRequest request,
                       @AuthenticationPrincipal AuthenticatedUser user) {
        authService.logout(user, request.refreshToken());
    }
}
