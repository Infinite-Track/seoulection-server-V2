package com.seoulection.identity.auth.adapter.in.web;

import com.seoulection.identity.auth.application.port.in.ChangePasswordUseCase;
import com.seoulection.identity.auth.application.port.in.WithdrawUseCase;
import com.seoulection.common.response.ApiResponse;
import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.identity.auth.application.dto.command.ChangePasswordCommand;
import com.seoulection.identity.auth.adapter.in.web.dto.request.ChangePasswordRequest;
import com.seoulection.identity.auth.adapter.in.web.dto.request.WithdrawalRequest;
import com.seoulection.identity.auth.adapter.in.web.dto.response.TokenResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 계정의 자격증명 API(비밀번호 변경·탈퇴) — <b>전부 보호 엔드포인트다.</b>
 *
 * <p>⚠️ 같은 {@code /api/v1/users/me} 아래의 조회·닉네임 변경은 identity-core 의 {@code UserProfileController} 에 있다.
 * 토큰을 무효화해야 하는 것만 여기 남겼다(2026-09-17).
 *
 * <p>{@code SecurityConfig}에 아무것도 추가하지 않았다. 기본값이 {@code anyRequest().authenticated()}라
 * 공개 목록에 넣지 않으면 자동으로 보호된다(FR-005). 즉 <b>여기 아무 일도 안 한 것이 곧 보호</b>다.
 *
 * <p>대상 사용자는 경로 변수가 아니라 <b>토큰에서</b> 온다({@code @AuthenticationPrincipal}).
 * {@code /users/{id}}로 받으면 남의 id를 넣는 요청을 매번 막아야 하지만, {@code /me}는 그 공격면 자체가 없다.
 */
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class AccountController {

    private final ChangePasswordUseCase changePassword;
    private final WithdrawUseCase withdraw;

    /**
     * 비밀번호 변경 — 성공하면 <b>새 토큰 쌍</b>이 나온다.
     *
     * <p>변경과 동시에 이 사용자의 기존 토큰이 전부 죽기 때문이다(다른 기기 즉시 로그아웃).
     * 요청한 기기까지 튕겨내면 비밀번호를 바꿀 때마다 재로그인을 강요당하므로 새 토큰을 대신 준다 —
     * <b>클라이언트는 들고 있던 토큰을 반드시 이걸로 교체해야 한다.</b>
     */
    @PatchMapping("/me/password")
    public TokenResponse changePassword(@Valid @RequestBody ChangePasswordRequest request,
                                        @AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.bare(TokenResponse.from(changePassword.changePassword(
                user, new ChangePasswordCommand(request.currentPassword(), request.newPassword()))));
    }

    /**
     * 회원 탈퇴 — 인증된 현재 사용자를 soft-delete하고 모든 토큰을 무효화한다(전 기기 즉시 로그아웃).
     *
     * <p>본문은 <b>애플 계정만</b> 보낸다({@code appleAuthorizationCode}). 애플 계정이면 애플 토큰을 먼저 폐기하고,
     * 코드가 없으면 400 이다 — 프론트는 {@code appleAccount} 를 보고 탈퇴 전에 애플 재인증을 띄운다.
     * 그 밖의 계정은 본문 없이 부른다(보내도 무시된다).
     * 본문·봉투 없이 204. 클라이언트는 로컬 토큰을 폐기하고 로그인 화면으로 보낸다.
     */
    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdraw(@AuthenticationPrincipal AuthenticatedUser user,
                         @RequestBody(required = false) WithdrawalRequest request) {
        withdraw.withdraw(user, request == null ? null : request.appleAuthorizationCode());
    }
}
