package com.seoulection.common.security;

import java.time.Instant;

/**
 * 검증된 토큰에서 복원된 <b>"지금 이 요청을 보낸 사용자"</b>.
 *
 * <p>도메인 컨트롤러는 {@code @AuthenticationPrincipal AuthenticatedUser user}로 이것만 넘겨받는다.
 * 인증 여부 판별은 이미 필터에서 끝났으므로, 컨트롤러에는 인증 코드가 한 줄도 없다.
 *
 * <p><b>왜 {@code common}에 있나:</b> 인증은 {@code skin}·{@code product}가 모두 필요로 하는 횡단 관심사다.
 * 이 타입을 {@code user} 도메인에 두면 {@code skin → user} 도메인 간 직접 결합이 생긴다.
 *
 * <p><b>⚠️ Spring Security의 {@code UserDetails}를 구현하지 않는다.</b> 구현하면 도메인 주체가
 * Security 타입에 묶이고, 이 record를 쓰는 모든 컨트롤러가 Security를 import하게 된다.
 * {@code UsernamePasswordAuthenticationToken}으로 감싸는 일은 {@code common.security} 안(필터)에서만 일어난다.
 *
 * <p><b>담지 않는 것:</b> 이메일·닉네임·비밀번호. 요청 처리에 필요 없는 정보를 SecurityContext에 실어 나르지 않는다.
 *
 * @param userId    사용자 PK. <b>게스트도 {@code users} 행을 가지므로 항상 채워진다</b>(null 아님) —
 *                  덕분에 설문·피부 리포트의 {@code userId}가 not null인 채로 유지된다.
 * @param tokenId   이 요청에 쓰인 액세스 토큰의 {@code jti}.
 *                  로그아웃 시 <b>어느 토큰을 블랙리스트에 올릴지 지목</b>하기 위해 필요하다.
 * @param expiresAt 이 토큰의 만료 시각. 블랙리스트 항목의 TTL을 <b>정확히 남은 수명만큼</b>만 잡기 위해 필요하다
 *                  — 그래야 어차피 만료로 죽을 토큰의 기록이 저장소에 영원히 쌓이지 않는다(SC-008).
 * @param role      권한 등급. 경로별 인가는 {@code SecurityConfig}가 <b>authority</b>로 판정하므로
 *                  컨트롤러가 이 값으로 직접 분기할 일은 거의 없다 — 예외는 회원가입이다
 *                  (게스트 토큰을 들고 온 가입만 승격 경로로 보낸다).
 */
public record AuthenticatedUser(Long userId, String tokenId, Instant expiresAt, UserRole role) {

    /** 아직 가입하지 않은 방문자인가. */
    public boolean isGuest() {
        return role == UserRole.GUEST;
    }
}
