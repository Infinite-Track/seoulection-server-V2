package com.seoulection.user.presentation;

import com.seoulection.common.ApiResponse;
import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.user.application.AuthService;
import com.seoulection.user.application.dto.command.LoginCommand;
import com.seoulection.user.application.dto.command.SignUpCommand;
import com.seoulection.user.application.dto.result.UserResult;
import com.seoulection.user.presentation.dto.request.LoginRequest;
import com.seoulection.user.presentation.dto.request.LogoutRequest;
import com.seoulection.user.presentation.dto.request.RefreshRequest;
import com.seoulection.user.presentation.dto.request.SignUpRequest;
import com.seoulection.user.presentation.dto.response.GuestTokenResponse;
import com.seoulection.user.presentation.dto.response.LoginResponse;
import com.seoulection.user.presentation.dto.response.TokenResponse;
import com.seoulection.user.presentation.dto.response.UserResponse;
import jakarta.servlet.http.HttpServletRequest;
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

    private final AuthService authService;

    /**
     * 회원가입. <b>게스트 토큰을 {@code Authorization} 헤더에 달고 부르면 그 게스트 행이 승격된다</b> —
     * 게스트로 남긴 설문·피부 리포트가 그대로 계정의 것이 된다.
     *
     * <p><b>공개 엔드포인트라 {@code user}는 {@code null}일 수 있다</b>(토큰 없는 평범한 가입).
     * 게다가 필터는 <b>검증에 실패한 토큰도 조용히 통과</b>시키므로(주체를 비운 채),
     * 만료된 게스트 토큰으로 가입하면 승격 없이 신규 가입이 된다 — 가입 자체는 성공하고
     * 게스트 때의 데이터만 따라오지 않는다. 안전한 방향의 실패지만 사용자에게는 보이지 않는다.
     *
     * <p>{@code role}이 {@code USER}인 토큰(이미 로그인한 사람)은 승격 대상이 아니다. 그 경우
     * 자기 계정을 덮어쓰는 대신 평범한 신규 가입으로 처리한다.
     */
    @PostMapping("/signup")
    public UserResponse signup(@Valid @RequestBody SignUpRequest request,
                               @AuthenticationPrincipal AuthenticatedUser user) {
        Long guestUserId = user != null && user.isGuest() ? user.userId() : null;
        UserResult created = authService.signUp(
                new SignUpCommand(request.email(), request.password(), request.nickname(),
                        request.ageOver14(), request.birthYear(), guestUserId));
        return ApiResponse.bare(UserResponse.from(created));
    }

    /**
     * 게스트 진입 — 가입하지 않은 방문자에게 설문·피부 분석·추천만 가능한 토큰을 준다.
     *
     * <p><b>공개 엔드포인트다.</b> 토큰을 받기 위한 입구라 토큰을 요구할 수 없다.
     * 광고 링크로 들어온 방문자의 흐름(설문 → 촬영 → 결과)이 여기서 시작된다.
     *
     * <p>IP 추출은 웹 관심사라 여기서 하고 application에는 문자열만 넘긴다.
     */
    @PostMapping("/guest")
    public GuestTokenResponse guest(HttpServletRequest request) {
        return ApiResponse.bare(GuestTokenResponse.from(
                authService.issueGuestToken(clientIpOf(request))));
    }

    /**
     * 호출자 IP.
     *
     * <p><b>🔴 {@code X-Forwarded-For}를 직접 읽지 않는다 — 지금 그러면 제한이 통째로 무력화된다.</b>
     * 현재 api-server 앞에는 아무것도 없어서(운영 compose가 8080을 직접 퍼블리시한다) 클라이언트가
     * 그 헤더를 마음대로 지어낼 수 있다. 헤더를 믿는 순간 매 요청 다른 IP를 대면 그만이다.
     *
     * <p><b>🔴 그래서 리버스 프록시를 붙일 때 반드시 함께 할 일이 있다:</b>
     * {@code server.forward-headers-strategy=FRAMEWORK}를 켜야 한다. 안 켜면 프록시를 붙인 순간
     * 모든 요청의 {@code getRemoteAddr()}가 <b>프록시 IP 하나</b>가 되어 전 사용자가 한 버킷을 공유하고, 정상 사용자끼리 서로를 막는다. 켜면 Spring의 {@code ForwardedHeaderFilter}가 검증된 헤더를 반영해
     * 이 메서드가 그대로 진짜 IP를 돌려준다 — <b>이 코드는 손댈 필요가 없고, 스위치는 그 프로퍼티 하나다.</b>
     */
    private String clientIpOf(HttpServletRequest request) {
        return request.getRemoteAddr();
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
