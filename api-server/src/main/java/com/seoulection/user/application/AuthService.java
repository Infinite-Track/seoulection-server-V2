package com.seoulection.user.application;

import com.seoulection.user.application.dto.command.LoginCommand;
import com.seoulection.user.application.dto.result.LoginResult;
import com.seoulection.user.application.dto.result.UserResult;
import com.seoulection.user.domain.vo.TokenPair;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 인증(발급·갱신·로그아웃) 유스케이스.
 *
 * <p><b>자격 검증은 {@link UserService}가 그대로 한다.</b> 이 클래스는 "검증된 사용자에게 토큰을 준다"만
 * 얹는다 — 비밀번호 대조 책임을 여기로 옮기면 UserService가 하는 일이 모호해진다.
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserService userService;
    private final TokenIssuer tokenIssuer;

    /**
     * 로그인 → 자격 검증 후 토큰 쌍 발급.
     *
     * <p><b>주의:</b> 리프레시 토큰은 발급만 되고 <b>아직 저장되지 않는다</b>(Phase 5의 RefreshTokenStore).
     * 즉 지금은 갱신에 쓸 수 없다. 액세스 토큰 30분이 지나면 재로그인해야 한다.
     */
    public LoginResult login(LoginCommand command) {
        UserResult user = userService.login(command); // 실패 시 AuthException → 401
        TokenPair tokens = tokenIssuer.issue(user.id());
        return new LoginResult(user, tokens);
    }
}
