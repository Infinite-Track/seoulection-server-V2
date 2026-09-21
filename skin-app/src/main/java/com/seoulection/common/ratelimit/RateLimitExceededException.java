package com.seoulection.common.ratelimit;

import java.time.Duration;

/**
 * 허용된 호출 횟수를 넘겼다. → 429 {@code TOO_MANY_REQUESTS}
 *
 * <p>도메인 예외들({@code SkinAnalysisException} 등)과 달리 {@code common}에 있다 —
 * 횟수 제한이 특정 도메인의 개념이 아니기 때문이다({@link RateLimiter}와 같은 이유).
 *
 * <p>{@code retryAfter}를 들고 다니는 이유: 429만 주고 언제 풀리는지 알려주지 않으면 클라이언트가
 * <b>계속 두드리는 것 말고 할 수 있는 게 없다.</b> 전역 핸들러가 이 값을 {@code Retry-After} 헤더로 내보낸다.
 *
 * <p>{@code userMessage}는 사용자에게 그대로 보인다 — 한도가 무엇인지(1회인지 주 2회인지)는
 * 호출자가 알고 있으므로 메시지도 호출자가 만든다.
 */
public class RateLimitExceededException extends RuntimeException {

    private final Duration retryAfter;
    private final String userMessage;

    public RateLimitExceededException(String userMessage, Duration retryAfter, String internalDetail) {
        super(internalDetail);
        this.userMessage = userMessage;
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }

    public String userMessage() {
        return userMessage;
    }
}
