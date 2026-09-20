package com.seoulection.identity.auth.application.port.out;

import com.seoulection.configuration.security.TokenGenerationStore;

import java.time.Duration;
import java.util.Optional;

/**
 * 리프레시 토큰 보관 <b>포트</b>. 구현(어댑터)은 {@code user.infrastructure.persistence.redis}에 있다.
 *
 * <p>토큰을 <b>취소 가능한 저장소</b>에 둔다는 것이 이 포트의 존재 이유다.
 * 저장소에 없는 리프레시 토큰은 (서명이 유효하든 말든) 무효다.
 */
public interface RefreshTokenStore {

    /**
     * 발급된 리프레시 토큰을 보관한다. {@code ttl}이 지나면 저장소가 알아서 지운다.
     *
     * <p><b>{@code generation}을 함께 보관하는 이유:</b> 리프레시 토큰은 불투명 랜덤 문자열이라
     * <b>토큰 자체에는 아무 정보도 없다</b>(액세스 토큰의 클레임에 해당하는 것이 없다). 여기 적어두지 않으면
     * 나중에 {@link TokenGenerationStore}의 현재 세대와 비교할 수가 없고, 그러면 공격자가 옛 리프레시로
     * <b>새 액세스 토큰을 발급받아 그대로 복귀</b>한다 — 비밀번호 변경이 무력화된다.
     */
    void save(String token, Long userId, long generation, Duration ttl);

    /**
     * 토큰을 <b>소비</b>한다 — 조회와 삭제를 한 번에, <b>원자적으로</b> 한다.
     *
     * <p><b>메서드 이름이 {@code find}가 아니라 {@code consume}인 이유:</b> 갱신은 회전을 동반한다.
     * 한 번 쓴 리프레시 토큰은 즉시 죽어야 하고(FR-012), 동시에 들어온 두 요청 중
     * <b>정확히 하나만</b> 성공해야 한다(FR-013).
     *
     * <p>구현이 "조회 후 삭제" 두 단계로 하면 두 요청이 조회를 나란히 통과해 <b>둘 다 갱신에 성공</b>한다.
     * 이 이름은 구현자에게 "이건 원자적 단일 연산이어야 한다"고 말해준다.
     *
     * @return 토큰의 주인과 발급 당시의 세대. 토큰이 없거나 이미 소비됐으면 빈 값.
     */
    Optional<StoredRefreshToken> consume(String token);

    /** 저장소에 보관된 리프레시 토큰의 내용. */
    record StoredRefreshToken(Long userId, long generation) {
    }
}
