package com.seoulection.common.ratelimit;

import java.time.Duration;

/**
 * 호출 횟수 제한 <b>포트</b>. 구현(어댑터)은 {@code common.ratelimit.RedisRateLimiter}.
 *
 * <p><b>왜 {@code common}에 있나:</b> {@link com.seoulection.configuration.security.TokenVerifier}와 같은 이유다.
 * 횟수 제한은 특정 도메인의 개념이 아니라 여러 도메인이 필요로 하는 횡단 관심사다
 * (지금은 피부 분석·게스트 발급 둘이 쓴다). 어느 한 도메인에 두면 다른 도메인이 그 도메인을 import하게 된다.
 *
 * <p><b>정책(몇 번·얼마 동안)은 여기 없다.</b> "게스트는 1회, 정식 사용자는 주 2회" 같은 값은 그것을 아는
 * 호출자가 넘긴다 — 이 포트는 "센다"만 안다.
 */
public interface RateLimiter {

    /**
     * {@code key}의 사용 횟수를 하나 올리고 한도 초과 여부를 판정한다.
     *
     * <p><b>창(window)은 첫 호출부터 시작한다</b> — 달력 기준(예: 매주 월요일 리셋)이 아니다.
     * 달력 기준으로 하면 경계에서 두 배가 샌다: 주 2회 정책인데 일요일 2회 + 월요일 2회로
     * <b>이틀에 4회</b>가 가능하다. 첫 호출부터 재면 그 창이 아예 없다.
     *
     * <p><b>한도를 넘은 호출도 카운터를 올린다.</b> 창의 만료 시각은 첫 호출 때 고정되므로
     * 계속 두드려도 차단이 연장되지는 않는다 — 숫자만 커질 뿐 해가 없고, 판정을 단일 원자 연산으로
     * 유지할 수 있다(읽고 나서 조건부로 올리면 그 사이가 race다).
     *
     * @param limit  창 안에서 허용할 최대 횟수
     * @param window 창의 길이. 첫 호출 시점부터 잰다.
     * @return 허용 여부와 <b>남은 대기 시간</b>. 대기 시간은 창의 잔여 TTL이라
     *         사용자에게 "언제 다시 가능한지"를 정확히 알려줄 수 있다({@code Retry-After}).
     */
    Decision tryConsume(String key, int limit, Duration window);

    /**
     * 직전 {@link #tryConsume}로 쓴 1회를 되돌린다. 호출자의 책임이 아닌 실패(예: 사진에서 얼굴 미검출)를
     * 횟수에서 빼기 위한 것이다.
     *
     * <p><b>창은 건드리지 않는다</b> — 남은 TTL을 그대로 두어 되돌림이 차단을 연장하거나 리셋하지 않는다.
     * 키가 이미 만료됐거나 값이 0이면 아무것도 하지 않는다. 없는 키에 {@code DECR}을 하면
     * <b>TTL 없는 음수 키</b>가 생겨 그 사용자에게 영구히 여분 횟수가 생긴다.
     *
     * <p>⚠️ <b>허용된 호출에 대해서만</b> 부를 것. 막힌 호출을 되돌리면 실제로 쓰지 않은 횟수가 생긴다.
     */
    void refund(String key);

    /**
     * @param allowed    한도 안이면 {@code true}
     * @param retryAfter 창이 끝날 때까지 남은 시간. {@code allowed=true}일 때도 채워진다(정보성).
     */
    record Decision(boolean allowed, Duration retryAfter) {
    }
}
