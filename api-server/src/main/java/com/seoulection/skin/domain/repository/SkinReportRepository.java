package com.seoulection.skin.domain.repository;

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
}
