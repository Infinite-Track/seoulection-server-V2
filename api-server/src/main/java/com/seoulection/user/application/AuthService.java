package com.seoulection.user.application;

import com.seoulection.common.UnauthenticatedException;
import com.seoulection.common.ratelimit.RateLimitExceededException;
import com.seoulection.common.ratelimit.RateLimiter;
import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.user.application.RefreshTokenStore.StoredRefreshToken;
import com.seoulection.user.application.dto.command.ChangePasswordCommand;
import com.seoulection.user.application.dto.command.LoginCommand;
import com.seoulection.user.application.dto.command.SignUpCommand;
import com.seoulection.user.application.dto.result.LoginResult;
import com.seoulection.user.application.dto.result.UserResult;
import com.seoulection.user.domain.vo.IssuedToken;
import com.seoulection.user.domain.vo.TokenPair;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * 인증(발급·갱신·무효화) 유스케이스.
 *
 * <p><b>자격 검증은 {@link UserService}가 그대로 한다.</b> 이 클래스는 "검증된 사용자에게 토큰을 준다"와
 * "토큰을 죽인다"만 얹는다 — 비밀번호 대조 책임을 여기로 옮기면 UserService가 하는 일이 모호해진다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserService userService;
    private final TokenIssuer tokenIssuer;
    private final RefreshTokenStore refreshTokenStore;
    private final AccessTokenBlacklist accessTokenBlacklist;
    private final TokenGenerationStore tokenGenerationStore;
    private final RateLimiter rateLimiter;

    /**
     * 게스트 행의 유효 기한 = <b>게스트 액세스 토큰의 수명</b>. 토큰이 죽으면 그 행을 계정에 붙일 방법이
     * 없으므로 두 값은 반드시 같아야 한다 — 따로 적으면 조용히 어긋난다.
     * ({@code SecurityConfig}와 같은 방식의 필드 주입: {@code @RequiredArgsConstructor}는 final 필드만 받는다.)
     */
    @Value("${jwt.access-token-ttl}")
    private Duration guestTokenTtl;

    @Value("${auth.guest.rate-limit.limit}")
    private int guestIssueLimit;
    @Value("${auth.guest.rate-limit.window}")
    private Duration guestIssueWindow;

    /**
     * 회원가입 → 가입 처리 후, <b>승격된 경우에 한해</b> 그 사용자의 기존 토큰을 전부 무효화한다.
     *
     * <p><b>왜 무효화가 필요한가:</b> 승격은 게스트 행의 내용을 바꿀 뿐 PK를 바꾸지 않는다. 그래서
     * 가입 직전에 쓰던 게스트 토큰({@code role=GUEST})이 만료까지 그대로 살아 있고, 그 토큰으로
     * 이제 정식 계정이 된 이 행에 계속 접근할 수 있다. {@link User#promote}의 재승격 차단이
     * 계정 탈취는 막지만, "가입했는데 아직 게스트 권한인 토큰"이 남는 것 자체가 어긋난 상태다.
     *
     * <p><b>가입 결과에 토큰을 담아 주지는 않는다.</b> 기존 계약대로 클라이언트는 가입 후 로그인을 부른다 —
     * 여기서 토큰을 주기 시작하면 "가입=로그인"이 되어 이메일 인증 같은 걸 나중에 끼워 넣을 자리가 없어진다.
     */
    public UserResult signUp(SignUpCommand command) {
        UserResult user = userService.signUp(command);
        if (command.guestUserId() != null) {
            tokenGenerationStore.invalidateAll(user.id());
        }
        return user;
    }

    /**
     * 게스트 진입 → {@code users} 행을 만들고 <b>액세스 토큰만</b> 발급한다(리프레시 없음).
     *
     * <p>자격 검증이 없다 — 그게 요점이다. 광고 링크로 들어온 사람이 아무것도 입력하지 않고
     * 설문·피부 분석까지 진행할 수 있게 하는 입구다.
     *
     * <p><b>IP 기준으로 발급 횟수를 제한한다.</b> 게스트의 분석 한도는 {@code userId} 기준인데 게스트는
     * 토큰마다 {@code userId}가 새로 생기므로, <b>발급을 막지 않으면 분석 한도가 무의미해진다</b>
     * (토큰을 다시 받으면 카운터도 0에서 시작한다). 두 제한은 한 쌍으로만 의미가 있다 —
     * 실질 상한은 {@code (IP당 발급 횟수) × (토큰당 분석 횟수)}다.
     *
     * <p>⚠️ <b>IP는 약한 식별자다.</b> 광고 유입은 모바일이고, 캐리어 NAT 뒤에서 수천 명이 한 IP를
     * 공유한다. 한도를 낮게 잡으면 정상 사용자가 서로를 막는다 — 그래서 이쪽은 넉넉히 두고
     * 실제 방어는 토큰당 분석 한도가 맡는다. 캠페인 시작 후 429 발생량을 보고 조정할 것.
     *
     * @param clientIp 호출자 IP. 웹 타입({@code HttpServletRequest})을 여기까지 들이지 않기 위해
     *                 컨트롤러가 뽑아서 넘긴다.
     */
    public IssuedToken issueGuestToken(String clientIp) {
        RateLimiter.Decision decision = rateLimiter.tryConsume(
                "guest-issue:ip:" + clientIp, guestIssueLimit, guestIssueWindow);
        if (!decision.allowed()) {
            log.warn("게스트 발급 한도 초과: ip={}, limit={}", clientIp, guestIssueLimit);
            throw new RateLimitExceededException(
                    "요청이 너무 많아요. 잠시 후 다시 시도해 주세요.",
                    decision.retryAfter(),
                    "게스트 발급 한도 초과: ip=%s, limit=%d".formatted(clientIp, guestIssueLimit));
        }

        UserResult guest = userService.createGuest(guestTokenTtl);
        return tokenIssuer.issueGuestAccessToken(guest.id(), tokenGenerationStore.current(guest.id()));
    }

    /** 로그인 → 자격 검증 후 토큰 쌍 발급. 리프레시는 저장소에 보관해야 나중에 갱신·취소할 수 있다. */
    public LoginResult login(LoginCommand command) {
        UserResult user = userService.login(command); // 실패 시 AuthException → 401
        TokenPair tokens = issueAndStore(user.id(), tokenGenerationStore.current(user.id()));
        return new LoginResult(user, tokens);
    }

    /**
     * 갱신 → <b>회전</b>. 쓴 리프레시 토큰은 죽고 새것으로 교체된다.
     *
     * <p>{@code consume()}이 원자적이므로, 같은 토큰으로 동시에 들어온 요청 중
     * <b>정확히 하나만</b> 여기를 통과한다(FR-013).
     */
    public TokenPair refresh(String refreshToken) {
        StoredRefreshToken stored = refreshTokenStore.consume(refreshToken)
                // 없음 / 만료 / 이미 회전됨 / 위조 — 넷을 구분하지 않는다(SC-003).
                .orElseThrow(() -> new UnauthenticatedException("로그인이 필요합니다."));

        // ⚠️ 이 검사가 없으면 비밀번호 변경이 무력화된다. 공격자가 들고 있던 옛 리프레시로 갱신하면
        // 새 액세스 토큰이 현재 세대로 발급되어, 죽었어야 할 세션이 그대로 되살아난다.
        long currentGeneration = tokenGenerationStore.current(stored.userId());
        if (stored.generation() != currentGeneration) {
            log.info("옛 세대의 리프레시 토큰 사용 시도: userId={}, tokenGen={}, currentGen={}",
                    stored.userId(), stored.generation(), currentGeneration);
            throw new UnauthenticatedException("로그인이 필요합니다.");
        }
        return issueAndStore(stored.userId(), currentGeneration);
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
                .filter(stored -> !stored.userId().equals(user.userId()))
                .ifPresent(stored -> log.warn(
                        "로그아웃 요청의 리프레시 토큰 소유자가 액세스 토큰 주체와 다르다: refreshOwner={}, accessSubject={}",
                        stored.userId(), user.userId()));

        accessTokenBlacklist.revoke(user.tokenId(), user.expiresAt());
    }

    /**
     * 비밀번호 변경 → <b>다른 기기의 세션을 전부 즉시 끊고</b>, 요청한 기기에는 새 토큰 쌍을 준다.
     *
     * <p><b>왜 전부 끊나:</b> 비밀번호를 바꾸는 가장 흔한 이유는 "털린 것 같아서"다. 공격자의 세션이
     * 그대로 살아있으면 비밀번호를 바꾼 의미가 없다 — 리프레시가 2주짜리라 최대 2주를 더 뚫린다.
     *
     * <p><b>왜 요청한 기기는 살리나:</b> 방금 본인 확인(현재 비밀번호)까지 마친 기기다. 여기까지 튕겨내면
     * 비밀번호를 바꿀 때마다 재로그인을 강요당한다. 새로 발급한 토큰 쌍을 응답으로 돌려주므로
     * 클라이언트는 들고 있던 토큰을 <b>반드시</b> 이걸로 교체해야 한다(옛것은 이미 죽었다).
     */
    public TokenPair changePassword(AuthenticatedUser user, ChangePasswordCommand command) {
        userService.changePassword(user.userId(), command); // 현재 비밀번호가 틀리면 여기서 400

        // 순서가 중요하다: 세대를 먼저 올리고, 그 새 세대로 발급한다.
        // 거꾸로 하면 방금 발급한 새 토큰이 옛 세대가 되어 곧바로 죽는다.
        long newGeneration = tokenGenerationStore.invalidateAll(user.userId());
        return issueAndStore(user.userId(), newGeneration);
    }

    /**
     * 회원 탈퇴 — 비밀번호 재확인 후 soft-delete 하고, <b>이 사용자의 모든 토큰을 무효화</b>한다.
     *
     * <p><b>왜 토큰 무효화가 필수인가:</b> 액세스 토큰은 필터에서 DB 조회 없이 검증되므로, soft-delete만으로는
     * 아직 살아있는 액세스 토큰(gen 일치)이 사용자 행을 안 읽는 엔드포인트(예: 설문 제출)에 도달할 수 있다.
     * 세대를 올리면 액세스·리프레시가 <b>필터 단계에서</b> 즉시 거부된다.
     */
    public void withdraw(AuthenticatedUser user, String password) {
        userService.withdraw(user.userId(), password); // 비번 틀리면 400으로 여기서 끝
        tokenGenerationStore.invalidateAll(user.userId());
    }

    private TokenPair issueAndStore(Long userId, long generation) {
        TokenPair tokens = tokenIssuer.issue(userId, generation);
        IssuedToken refresh = tokens.refreshToken();
        refreshTokenStore.save(refresh.value(), userId, generation, ttlUntil(refresh.expiresAt()));
        return tokens;
    }

    /** 저장소 TTL은 토큰의 만료 시각과 일치시킨다 — 두 곳에 수명을 따로 적으면 어긋난다. */
    private Duration ttlUntil(Instant expiresAt) {
        return Duration.between(Instant.now(), expiresAt);
    }
}
