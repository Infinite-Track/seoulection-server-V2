package com.seoulection.notification.domain.entity;

import java.time.Instant;

/**
 * 한 사용자의 <b>한 기기</b>에 도달하기 위한 등록 정보.
 *
 * <p>순수 도메인이다 — JPA 를 모른다(Constitution 원칙 IV). 영속 매핑은 {@code infrastructure} 가 갖는다.
 *
 * @param userId       소유 사용자. ⚠️ identity 의 사용자를 가리키는 <b>식별자일 뿐</b>이다 —
 *                     외래키가 아니고, 이 서비스는 그 행의 존재를 확인하지 않는다(FR-023b).
 * @param deviceToken  외부 제공자가 기기를 지목하는 값
 * @param platform     기기 종류
 * @param revokedAt    더 이상 유효하지 않다고 확인된 시각. null = 살아 있음.
 *                     ⚠️ 지우지 않고 시각으로 남긴다 — "언제부터 못 보냈나"를 물을 수 있어야 한다.
 */
public record DeviceRegistration(
        Long id,
        Long userId,
        String deviceToken,
        DevicePlatform platform,
        Instant revokedAt
) {
    public boolean isActive() {
        return revokedAt == null;
    }
}
