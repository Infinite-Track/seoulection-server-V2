package com.seoulection.common.ratelimit;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * Redis 고정 창(fixed window) 카운터. 창은 <b>첫 호출부터</b> 시작한다.
 *
 * <p><b>⚠️ 왜 Lua인가 — {@code INCR} 다음 {@code EXPIRE}는 race다.</b> 두 명령 사이에 프로세스가 죽거나
 * 연결이 끊기면 <b>TTL 없는 키가 영구히 남는다.</b> 그 사용자는 창이 영원히 끝나지 않아 다시는 통과하지
 * 못하고, 키는 Redis에 계속 쌓인다. 스크립트는 Redis에서 <b>단일 원자 단위로</b> 실행되므로 그 틈이 없다.
 * (이 저장소는 같은 종류의 함정을 이미 겪었다 — likely-mistakes #14c의 {@code GET} 후 {@code DEL}.)
 *
 * <p><b>왜 라이브러리(Bucket4j 등)를 안 쓰나:</b> 필요한 것이 카운터 하나뿐인데, 이 프로젝트는 의존성 하나가
 * Jackson 2를 전이로 끌고 오면 클래스패스가 오염된다(#14·#14a에서 두 번 겪었다). Redis는 이미 쓰고 있다.
 */
@Component
@RequiredArgsConstructor
public class RedisRateLimiter implements RateLimiter {

    /**
     * 증가 · 최초 1회 만료 설정 · 잔여 TTL 조회를 한 번에 한다.
     *
     * <p>{@code count == 1}일 때만 {@code EXPIRE}하는 것이 핵심이다 — 매번 걸면 두드릴 때마다 창이
     * 연장되어 <b>차단이 영원히 풀리지 않는다.</b> 뒤의 {@code ttl < 0} 가드는 어떤 이유로든 만료가
     * 빠진 키(예: 이 스크립트 이전 버전이 남긴 키)를 스스로 고치기 위한 것이다.
     */
    private static final RedisScript<List> SCRIPT = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
              redis.call('EXPIRE', KEYS[1], ARGV[2])
            end
            local ttl = redis.call('TTL', KEYS[1])
            if ttl < 0 then
              redis.call('EXPIRE', KEYS[1], ARGV[2])
              ttl = tonumber(ARGV[2])
            end
            if count > tonumber(ARGV[1]) then
              return {0, ttl}
            end
            return {1, ttl}
            """, List.class);

    private final StringRedisTemplate redis;

    @Override
    public Decision tryConsume(String key, int limit, Duration window) {
        List<?> result = redis.execute(SCRIPT, List.of(key),
                String.valueOf(limit), String.valueOf(window.toSeconds()));

        if (result == null || result.size() < 2) {
            // 스크립트는 항상 2개짜리 배열을 돌려준다. 아니라면 Redis가 정상이 아니다.
            // ⚠️ 여기서 "일단 허용"으로 넘기면 장애 시 제한이 통째로 사라진다(유료 API가 열린다).
            throw new IllegalStateException("횟수 제한 판정에 실패했습니다: key=" + key);
        }
        boolean allowed = ((Number) result.get(0)).intValue() == 1;
        Duration retryAfter = Duration.ofSeconds(((Number) result.get(1)).longValue());
        return new Decision(allowed, retryAfter);
    }
}
