package com.seoulection.survey.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA 리포지토리(영속성 엔티티 전용, 내부용).
 * 도메인 포트 {@code SurveyResponseRepository}는 {@link SurveyResponseRepositoryImpl}이 이걸 감싸 구현한다.
 */
interface SurveyResponseJpaRepository extends JpaRepository<SurveyResponseJpaEntity, Long> {
}
