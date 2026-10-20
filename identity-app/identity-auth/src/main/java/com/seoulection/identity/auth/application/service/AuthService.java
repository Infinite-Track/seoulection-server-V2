package com.seoulection.identity.auth.application.service;

import com.seoulection.configuration.security.TokenGenerationStore;

import com.seoulection.configuration.security.AccessTokenBlacklist;

import com.seoulection.configuration.security.UnauthenticatedException;
import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.identity.auth.application.port.in.AppleLoginUseCase;
import com.seoulection.identity.auth.application.port.in.ChangePasswordUseCase;
import com.seoulection.identity.auth.application.port.in.GoogleLoginUseCase;
import com.seoulection.identity.auth.application.port.in.LoginUseCase;
import com.seoulection.identity.auth.application.port.in.LogoutUseCase;
import com.seoulection.identity.auth.application.port.in.RefreshTokenUseCase;
import com.seoulection.identity.auth.application.port.in.WithdrawUseCase;
import com.seoulection.identity.auth.application.port.out.AppleAccountRevoker;
import com.seoulection.identity.auth.application.port.out.AppleIdentityVerifier;
import com.seoulection.identity.auth.application.port.out.RefreshTokenStore;
import com.seoulection.identity.auth.application.port.out.RefreshTokenStore.StoredRefreshToken;
import com.seoulection.identity.auth.application.port.out.SocialIdTokenVerifier;
import com.seoulection.identity.auth.application.port.out.TokenIssuer;
import com.seoulection.identity.auth.application.dto.command.ChangePasswordCommand;
import com.seoulection.identity.auth.application.dto.command.LoginCommand;
import com.seoulection.identity.auth.application.dto.command.SocialLoginCommand;
import com.seoulection.identity.auth.application.dto.result.LoginResult;
import com.seoulection.identity.auth.application.dto.result.UserResult;
import com.seoulection.identity.auth.domain.model.IssuedToken;
import com.seoulection.identity.auth.domain.model.TokenPair;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * 인증(발급·갱신·무효화) 유스케이스.
 *
 * <p><b>자격 검증은 {@link AccountService}가 그대로 한다.</b> 이 클래스는 "검증된 사용자에게 토큰을 준다"와
 * "토큰을 죽인다"만 얹는다 — 비밀번호 대조 책임을 여기로 옮기면 UserService가 하는 일이 모호해진다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService implements LoginUseCase, GoogleLoginUseCase, AppleLoginUseCase, RefreshTokenUseCase,
        LogoutUseCase, ChangePasswordUseCase, WithdrawUseCase {

    private final AccountService accountService;
    private final TokenIssuer tokenIssuer;
    private final RefreshTokenStore refreshTokenStore;
    private final AccessTokenBlacklist accessTokenBlacklist;
    private final TokenGenerationStore tokenGenerationStore;
    private final SocialIdTokenVerifier socialIdTokenVerifier;
    private final AppleIdentityVerifier appleIdentityVerifier;
    private final AppleAccountRevoker appleAccountRevoker;

    /**
     * 구글 로그인 — ID 토큰을 검증하고, 계정을 찾거나 만든 뒤 <b>우리 토큰</b>을 발급한다.
     *
     * <h2>⚠️ IP 기준 제한을 <b>일부러</b> 걸지 않았다 (2026-08-05 결정)</h2>
     * 처음에는 게스트 토큰 발급과 같은 이유로 IP 제한을 걸었다가 걷어냈다. 유추가 틀렸다:
     * <ul>
     *   <li><b>막지 못한다.</b> 유료 분석의 상한은 구글 계정 만들기의 어려움이 정한다(사용자별 분석 횟수 한도는
     *       2026-10-20 에 없앴다). 여기에 시간당 N회를 걸어봐야 계정이 여럿이면
     *       그 수만큼 그대로 통과한다 — 속도만 늦출 뿐 총량을 못 막는다.</li>
     *   <li><b>정상 사용자를 때린다.</b> 광고 유입은 모바일이고 캐리어 NAT 뒤에서 수천 명이 한 IP를
     *       공유한다. 게다가 <b>로그인은 반복된다</b>(토큰 만료·기기 여러 대·재설치) — 방문자당 대체로
     *       한 번뿐이던 게스트 발급과 성질이 다르다.</li>
     * </ul>
     * 즉 <b>막지 못하는 것을 막겠다고 정상 사용자 차단 위험을 사는 거래</b>였다.
     *
     * <p>🔴 <b>남용이 보이면 여기가 아니라 skin-app 분석 경로에 한도를 다시 둘 것.</b> 돈이 나가는 곳은 그쪽이다.
     * 이 엔드포인트 자체는 비싸지 않다(JWKS는 캐시되고, 나머지는 조회 한 번과 토큰 발급이다).
     */
    @Override
    public LoginResult loginWithGoogle(SocialLoginCommand command) {
        SocialIdTokenVerifier.SocialAccount account = socialIdTokenVerifier.verify(command.idToken());
        UserResult user = accountService.socialLogin(account, command);
        TokenPair tokens = issueAndStore(user.id(), tokenGenerationStore.current(user.id()));
        return new LoginResult(user, tokens);
    }

    /** 애플 로그인 — 구글과 같은 흐름이고, 계정 조회만 애플 {@code sub} 기준이다({@link AccountService#appleLogin}). */
    @Override
    public LoginResult loginWithApple(SocialLoginCommand command) {
        SocialIdTokenVerifier.SocialAccount account = appleIdentityVerifier.verify(command.idToken());
        UserResult user = accountService.appleLogin(account, command);
        TokenPair tokens = issueAndStore(user.id(), tokenGenerationStore.current(user.id()));
        return new LoginResult(user, tokens);
    }

    /** 로그인 → 자격 검증 후 토큰 쌍 발급. 리프레시는 저장소에 보관해야 나중에 갱신·취소할 수 있다. */
    @Override
    public LoginResult login(LoginCommand command) {
        UserResult user = accountService.login(command); // 실패 시 AuthException → 401
        TokenPair tokens = issueAndStore(user.id(), tokenGenerationStore.current(user.id()));
        return new LoginResult(user, tokens);
    }

    /**
     * 갱신 → <b>회전</b>. 쓴 리프레시 토큰은 죽고 새것으로 교체된다.
     *
     * <p>{@code consume()}이 원자적이므로, 같은 토큰으로 동시에 들어온 요청 중
     * <b>정확히 하나만</b> 여기를 통과한다(FR-013).
     */
    @Override
    public TokenPair refresh(String refreshToken) {
        StoredRefreshToken stored = refreshTokenStore.consume(refreshToken)
                // 없음 / 만료 / 이미 회전됨 / 위조 — 넷을 구분하지 않는다(SC-003).
                .orElseThrow(() -> new UnauthenticatedException("Please log in."));

        // ⚠️ 이 검사가 없으면 비밀번호 변경이 무력화된다. 공격자가 들고 있던 옛 리프레시로 갱신하면
        // 새 액세스 토큰이 현재 세대로 발급되어, 죽었어야 할 세션이 그대로 되살아난다.
        long currentGeneration = tokenGenerationStore.current(stored.userId());
        if (stored.generation() != currentGeneration) {
            log.info("옛 세대의 리프레시 토큰 사용 시도: userId={}, tokenGen={}, currentGen={}",
                    stored.userId(), stored.generation(), currentGeneration);
            throw new UnauthenticatedException("Please log in.");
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
    @Override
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
    @Override
    public TokenPair changePassword(AuthenticatedUser user, ChangePasswordCommand command) {
        accountService.changePassword(user.userId(), command); // 현재 비밀번호가 틀리면 여기서 400

        // 순서가 중요하다: 세대를 먼저 올리고, 그 새 세대로 발급한다.
        // 거꾸로 하면 방금 발급한 새 토큰이 옛 세대가 되어 곧바로 죽는다.
        long newGeneration = tokenGenerationStore.invalidateAll(user.userId());
        return issueAndStore(user.userId(), newGeneration);
    }

    /**
     * Google 전용 회원 탈퇴 — soft-delete 후 <b>이 사용자의 모든 토큰을 무효화</b>한다.
     *
     * <p><b>왜 토큰 무효화가 필수인가:</b> 액세스 토큰은 필터에서 DB 조회 없이 검증되므로, soft-delete만으로는
     * 아직 살아있는 액세스 토큰(gen 일치)이 사용자 행을 안 읽는 엔드포인트(예: 설문 제출)에 도달할 수 있다.
     * 세대를 올리면 액세스·리프레시가 <b>필터 단계에서</b> 즉시 거부된다.
     */
    @Override
    public void withdraw(AuthenticatedUser user) {
        withdraw(user, null);
    }

    /**
     * 애플 계정이면 <b>먼저</b> 애플 토큰을 폐기하고, 성공했을 때만 탈퇴시킨다.
     *
     * <p>순서가 거꾸로면 폐기가 실패했을 때(코드 만료·다른 애플 계정) 우리 쪽 계정은 이미 지워져
     * 다시 시도할 방법이 없다 — 애플 쪽 연결만 영영 남는다.
     */
    @Override
    public void withdraw(AuthenticatedUser user, String appleAuthorizationCode) {
        String appleSubject = accountService.appleSubject(user.userId());
        if (appleSubject != null) {
            appleAccountRevoker.revoke(appleAuthorizationCode, appleSubject);
        }
        accountService.withdraw(user.userId());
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
