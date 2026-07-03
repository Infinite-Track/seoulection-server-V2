package com.seoulection.skin.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA 리포지토리(영속성 엔티티 전용, 내부용).
 * 도메인 포트 {@code SkinReportRepository}는 {@link SkinReportRepositoryImpl}이 이걸 감싸 구현한다.
 */
interface SkinReportJpaRepository extends JpaRepository<SkinReportJpaEntity, Long> {
}
