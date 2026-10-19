package com.seoulection.skin.application.service;

import com.seoulection.common.ratelimit.RateLimitExceededException;
import com.seoulection.common.ratelimit.RateLimiter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 사용자별 사진 분석 횟수 한도. 동기({@code /analyze})와 비동기({@code /analysis-requests}) 경로가 같은 키로 센다 —
 * 두 경로를 번갈아 부르면 한도가 두 배가 되는 구멍을 막기 위해서다.
 *
 * <p><b>인증이 걸려 있으니 안전하다는 것은 틀렸다.</b> 로그인한 사용자도 무제한으로 부를 수 있으면
 * 그게 곧 과금 구멍이다. 유료 외부 API 앞에는 신원 기준 한도가 반드시 있어야 한다.
 *
 * <p>키를 <b>{@code userId} 기준</b>으로 잡으므로 "1인당"이 정확히 강제된다. 분석은 로그인 필수라
 * 신원 없는 호출 경로가 없고, 따라서 <b>가입 절차가 곧 유료 호출의 관문</b>이다.
 *
 * <p>⚠️ 저장소 판정 실패는 <b>fail-closed</b>다({@code RedisRateLimiter}가 예외를 던진다).
 * fail-open이면 Redis 장애가 그대로 과금 사고가 된다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SkinAnalysisQuota {

    private final RateLimiter rateLimiter;

    @Value("${skin.analyze.rate-limit.limit}")
    private int analyzeLimit;
    @Value("${skin.analyze.rate-limit.window}")
    private Duration analyzeWindow;

    /** 분석 1회를 소진한다. 한도를 넘겼으면 {@link RateLimitExceededException}(→ 429 + {@code Retry-After}). */
    public void consume(Long userId) {
        RateLimiter.Decision decision =
                rateLimiter.tryConsume(quotaKey(userId), analyzeLimit, analyzeWindow);
        if (!decision.allowed()) {
            throw new RateLimitExceededException(
                    "Skin analysis is limited to %2$d times every %1$d days.".formatted(analyzeWindow.toDays(), analyzeLimit),
                    decision.retryAfter(),
                    "분석 한도 초과: userId=%d, limit=%d".formatted(userId, analyzeLimit));
        }
    }

    /**
     * 결과를 주지 못했으면 방금 쓴 1회를 돌려준다. 사유를 가리지 않는다 —
     * 사진 문제(얼굴 미검출·형식 거절)든 분석기 장애든, 사용자는 <b>결과 없이</b> 횟수만 잃게 된다.
     * 한도가 7일 2회라 안 돌려주면 실패 두 번으로 일주일 동안 분석을 못 한다(2026-10-13 운영에서 실제 발생).
     *
     * <p>⚠️ 되돌림 횟수에 상한이 없다 — 실패하는 사진을 반복해 보내면 외부 API 호출도 무제한이 된다.
     * 벤더가 실패 응답(422·400)을 과금하는지 확인되면 이 정책을 다시 볼 것(2026-10-14 결정).
     *
     * <p>되돌림이 실패해도(Redis 장애) 원래 예외(사용자 안내)를 가리지 않는다 — 1회를 잃는 쪽이
     * 사용자에게 500을 주는 것보다 낫다. 그래서 여기서 예외를 삼킨다.
     */
    public void refund(Long userId, String reason) {
        try {
            rateLimiter.refund(quotaKey(userId));
        } catch (RuntimeException refundFailure) {
            log.warn("분석 실패 횟수 되돌림 실패: userId={}, reason={}", userId, reason, refundFailure);
        }
    }

    static String quotaKey(Long userId) {
        return "analyze:user:" + userId;
    }
}
