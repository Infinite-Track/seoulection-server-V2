package com.seoulection.configuration.security.redis;

import com.seoulection.configuration.security.TokenGenerationStore;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

/**
 * 사용자별 토큰 세대를 Redis에 기록한다. 키 {@code user:{id}:tokenGen} → 값 {@code 정수}.
 *
 * <p><b>TTL을 걸지 않는다 — 의도적이다.</b> 다른 Redis 키들(리프레시·블랙리스트)은 "이벤트마다 쌓이는"
 * 기록이라 기한이 필수지만, 이건 <b>사용자당 정확히 하나</b>인 상태값이라 이벤트 수만큼 늘지 않는다.
 * (비밀번호를 100번 바꿔도 키는 여전히 하나다.)
 *
 * <p><b>⚠️ 단순히 "발급 시점부터 2주" TTL을 걸면 버그가 된다.</b> 키가 사라지면 현재 세대가 0으로
 * 돌아가는데, 그 사이 재로그인해 받은 <b>멀쩡한 토큰에는 1 이상이 찍혀 있어</b> 아직 만료도 안 된
 * 정상 사용자가 갑자기 튕겨나간다. (도장 시점에 TTL을 한 번만 거는 방식으로 짰다가 이 결론에 도달했다.)
 *
 * <p><b>TTL을 걸고 싶다면 조건이 있다 — 토큰을 발급할 때마다 TTL을 갱신해야 한다.</b> 그러면 카운터가
 * 항상 "가장 늦게 발급된 리프레시 토큰"보다 오래 살아, 키가 만료되는 시점엔 그 사용자의 살아있는 토큰이
 * 하나도 없음이 보장된다(리프레시 2주 · 액세스 30분). 발급 경로는 {@code AuthService.issueAndStore()}
 * 하나로 모여 있으므로 거기서 갱신하면 된다. <b>대신 "토큰을 발급하는 모든 경로는 이 TTL을 갱신한다"는
 * 불변식이 생긴다</b> — 새 발급 경로(소셜 로그인 등)가 이를 빠뜨리면 정상 사용자가 2주 뒤 조용히
 * 로그아웃되고, 재현이 어려운 제보로만 드러난다. 지금은 키 하나가 사용자당 수십 바이트라 그 복잡도를
 * 살 이유가 없다고 판단했다. Redis 메모리가 실제 병목이 되면 그때 바꾼다.
 *
 * <p><b>회원 탈퇴를 붙일 때</b> 이 키도 함께 지울 것 — 유일하게 스스로 사라지지 않는 키다.
 *
 * <p>Redis가 통째로 비면 세대가 0으로 돌아가고, 세대 1 이상인 토큰은 전부 거부된다 —
 * 즉 <b>안전한 쪽(재로그인)으로</b> 무너진다. 어차피 리프레시 토큰도 Redis에 있어 같이 사라지므로
 * 재로그인은 피할 수 없고, 남는 액세스 토큰의 수명은 최대 30분이다.
 */
// 🔴 토큰 모드에서만 만든다. 헤더 모드 서비스(skin·product·알림)는 JWT 라이브러리를 클래스패스에
//    두지 않으므로, 조건 없이 @Component 면 스캔 도중 NoClassDefFoundError 로 **기동이 죽는다**
//    (2026-09-02 실측: 알림 서비스에서 "org/springframework/security/oauth2/jwt/JwtDecoder").
@ConditionalOnProperty(name = "app.auth.mode", havingValue = "token", matchIfMissing = true)
@Repository
@RequiredArgsConstructor
public class RedisTokenGenerationStore implements TokenGenerationStore {

    private static final String KEY_PREFIX = "user:";
    private static final String KEY_SUFFIX = ":tokenGen";

    private final StringRedisTemplate redis;

    @Override
    public long current(Long userId) {
        String value = redis.opsForValue().get(key(userId));
        return value == null ? 0L : Long.parseLong(value);
    }

    /**
     * Redis {@code INCR} — <b>읽고·더하고·쓰기가 단일 원자 명령</b>이다. "get 후 set"으로 짜면 동시에
     * 들어온 두 무효화가 서로를 덮어써 세대가 한 번만 오르고, 한쪽 요청이 발급한 토큰이 조용히 살아남는다.
     */
    @Override
    public long invalidateAll(Long userId) {
        Long incremented = redis.opsForValue().increment(key(userId));
        if (incremented == null) {
            // INCR은 값을 반드시 돌려준다. null이면 Redis가 정상이 아니므로 "무효화됐다"고 넘어가면 안 된다.
            throw new IllegalStateException("토큰 세대를 올리지 못했습니다: userId=" + userId);
        }
        return incremented;
    }

    private String key(Long userId) {
        return KEY_PREFIX + userId + KEY_SUFFIX;
    }
}
