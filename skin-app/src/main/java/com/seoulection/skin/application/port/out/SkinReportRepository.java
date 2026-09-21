package com.seoulection.skin.application.port.out;

import com.seoulection.skin.domain.entity.SkinReport;

import java.util.Optional;

/**
 * 가공 리포트 저장소 <b>포트</b>(도메인이 정의하는 계약). JPA·jsonb 같은 기술은 여기 없다.
 * 구현(어댑터)은 {@code infrastructure.persistence.jpa.SkinReportRepositoryImpl}.
 *
 * <p>도메인·application은 이 인터페이스만 보고, 저장 기술을 갈아도 이 계약은 불변이다.
 */
public interface SkinReportRepository {

    SkinReport save(SkinReport report);

    Optional<SkinReport> findById(Long id);

    /**
     * 이 사용자의 <b>가장 최근</b> 리포트. "내 피부 프로필"은 이력 전체가 아니라 현재 상태이므로 하나만 본다.
     *
     * <p>가입만 하고 아직 분석하지 않은 사용자는 <b>빈 값</b>이다 — 오류가 아니라 정상 상태다.
     */
    Optional<SkinReport> findLatestByUserId(Long userId);
}
