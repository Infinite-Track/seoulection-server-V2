package com.seoulection.configuration.security;

import java.time.Instant;

/**
 * 로그아웃된 액세스 토큰의 무효화 목록 <b>포트</b>.
 *
 * <p><b>왜 필요한가:</b> JWT는 서명만 맞으면 유효하므로, 서버가 "이 토큰은 이제 안 된다"고 말할 방법이 없다.
 * 이게 없으면 로그아웃한 뒤에도 탈취된 액세스 토큰이 <b>남은 수명(최대 30분) 동안 계속 통한다.</b>
 *
 * <p>대가: 보호 요청마다 저장소 조회가 1회 늘고, 저장소가 죽으면 인증이 막힌다.
 * "완전 무상태"를 즉시 강제 로그아웃과 맞바꾼 것이며, 이는 의도된 선택이다.
 */
public interface AccessTokenBlacklist {

    /**
     * 토큰을 즉시 무효화한다.
     *
     * @param expiresAt 원래 만료 시각. 구현은 <b>이 시각까지만</b> 기록을 유지해야 한다 —
     *                  어차피 만료로 죽을 토큰을 영원히 기억할 이유가 없고,
     *                  기한을 안 걸면 로그아웃할 때마다 저장소가 무한히 커진다(SC-008).
     */
    void revoke(String tokenId, Instant expiresAt);

    boolean isRevoked(String tokenId);
}
