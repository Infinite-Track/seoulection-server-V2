package com.seoulection.configuration.security;

/**
 * 게이트웨이가 하류 서비스에 신원을 넘길 때 쓰는 <b>헤더 이름 계약</b>.
 *
 * <p>양쪽(게이트웨이·서비스)이 같은 이름을 써야 하므로 <b>한 곳에서만</b> 정의한다.
 * 문자열을 각자 적으면 오타 하나가 "인증이 통째로 안 걸리는" 결과를 낳는데,
 * 그 상태에서도 공개 엔드포인트는 멀쩡히 동작해서 눈치채기 어렵다.
 *
 * <p>🔴 <b>게이트웨이는 클라이언트가 보낸 이 헤더들을 먼저 제거한 뒤 자기 값을 붙여야 한다</b>(FR-010a).
 * 덮어쓰기에 의존하면 안 된다 — 클라이언트가 보낸 값이 살아남는 경로가 하나라도 있으면
 * <b>게이트웨이를 정상 통과하면서도 아무나 아무 사용자로 가장</b>할 수 있다.
 */
public final class AuthenticationHeaders {

    /**
     * 모든 신원 헤더의 접두사. <b>게이트웨이는 이 접두사로 시작하는 클라이언트 헤더를 전부 지운다</b>(대소문자 무관).
     *
     * <p>이름 셋을 하나씩 지우지 않고 접두사로 지우는 이유: 신원 헤더가 하나 늘어도(예: 역할) 제거 목록을
     * 고칠 필요가 없다. 목록 방식이면 새 헤더를 추가한 사람이 제거 목록을 빠뜨리는 순간 그 헤더는 위조 가능해진다.
     * 🔴 그러므로 <b>신원이 아닌 헤더에 이 접두사를 쓰지 말 것</b> — 클라이언트가 보내도 하류에 닿지 않는다.
     */
    public static final String PREFIX = "X-Seoulection-";

    /** 요청 주체의 사용자 PK. */
    public static final String USER_ID = PREFIX + "User-Id";

    /**
     * 이 요청에 쓰인 액세스 토큰의 {@code jti}.
     * ⚠️ 없으면 <b>로그아웃이 어느 토큰을 취소할지 지목할 수 없다.</b>
     */
    public static final String TOKEN_ID = PREFIX + "Token-Id";

    /**
     * 그 토큰의 만료 시각(epoch seconds).
     * ⚠️ 없으면 취소 기록의 TTL 을 남은 수명만큼만 잡을 수 없어 저장소에 기록이 영구히 쌓인다.
     */
    public static final String TOKEN_EXPIRES_AT = PREFIX + "Token-Expires-At";

    private AuthenticationHeaders() {
    }
}
