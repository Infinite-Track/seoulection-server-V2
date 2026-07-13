package com.seoulection.user.application;

import com.seoulection.common.UnauthenticatedException;
import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.user.application.dto.command.LoginCommand;
import com.seoulection.user.application.dto.result.LoginResult;
import com.seoulection.user.application.dto.result.UserResult;
import com.seoulection.user.domain.vo.IssuedToken;
import com.seoulection.user.domain.vo.TokenPair;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * 인증(발급·갱신) 유스케이스.
 *
 * <p><b>자격 검증은 {@link UserService}가 그대로 한다.</b> 이 클래스는 "검증된 사용자에게 토큰을 준다"만
 * 얹는다 — 비밀번호 대조 책임을 여기로 옮기면 UserService가 하는 일이 모호해진다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserService userService;
    private final TokenIssuer tokenIssuer;
    private final RefreshTokenStore refreshTokenStore;
    private final AccessTokenBlacklist accessTokenBlacklist;

    /** 로그인 → 자격 검증 후 토큰 쌍 발급. 리프레시는 저장소에 보관해야 나중에 갱신·취소할 수 있다. */
    public LoginResult login(LoginCommand command) {
        UserResult user = userService.login(command); // 실패 시 AuthException → 401
        TokenPair tokens = issueAndStore(user.id());
        return new LoginResult(user, tokens);
    }

    /**
     * 갱신 → <b>회전</b>. 쓴 리프레시 토큰은 죽고 새것으로 교체된다.
     *
     * <p>{@code consume()}이 원자적이므로, 같은 토큰으로 동시에 들어온 요청 중
     * <b>정확히 하나만</b> 여기를 통과한다(FR-013).
     */
    public TokenPair refresh(String refreshToken) {
        Long userId = refreshTokenStore.consume(refreshToken)
                // 없음 / 만료 / 이미 회전됨 / 위조 — 넷을 구분하지 않는다(SC-003).
                .orElseThrow(() -> new UnauthenticatedException("로그인이 필요합니다."));
        return issueAndStore(userId);
    }

    /**
     * 로그아웃 — 리프레시는 저장소에서 지우고, <b>아직 살아있는 액세스 토큰은 블랙리스트로 즉시 죽인다.</b>
     *
     * <p>액세스 토큰을 죽이지 않으면 로그아웃 후에도 그 토큰이 남은 수명(최대 30분) 동안 통한다.
     * 탈취된 상황에서 "로그아웃했는데 30분 더 뚫린다"는 것은 로그아웃이라 부를 수 없다.
     *
     * <p><b>멱등하다</b>(FR-017): 이미 없는 리프레시를 지우거나 이미 죽은 액세스를 다시 죽여도 예외가 아니다.
     */
    public void logout(AuthenticatedUser user, String refreshToken) {
        refreshTokenStore.consume(refreshToken)
                // 소유자 불일치는 거부하지 않는다 — 새 공격면이 아니다(남의 리프레시 토큰 32바이트를
                // 이미 알고 있다면 그냥 갱신해 계정을 쓰면 되지, 굳이 지울 이유가 없다).
                // 다만 정상 클라이언트에선 일어날 수 없는 일이라 탈취 신호로 보고 로그를 남긴다.
                .filter(owner -> !owner.equals(user.userId()))
                .ifPresent(owner -> log.warn(
                        "로그아웃 요청의 리프레시 토큰 소유자가 액세스 토큰 주체와 다르다: refreshOwner={}, accessSubject={}",
                        owner, user.userId()));

        accessTokenBlacklist.revoke(user.tokenId(), user.expiresAt());
    }

    private TokenPair issueAndStore(Long userId) {
        TokenPair tokens = tokenIssuer.issue(userId);
        IssuedToken refresh = tokens.refreshToken();
        refreshTokenStore.save(refresh.value(), userId, ttlUntil(refresh.expiresAt()));
        return tokens;
    }

    /** 저장소 TTL은 토큰의 만료 시각과 일치시킨다 — 두 곳에 수명을 따로 적으면 어긋난다. */
    private Duration ttlUntil(Instant expiresAt) {
        return Duration.between(Instant.now(), expiresAt);
    }
}
