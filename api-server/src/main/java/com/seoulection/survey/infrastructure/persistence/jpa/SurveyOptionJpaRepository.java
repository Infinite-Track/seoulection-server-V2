package com.seoulection.survey.infrastructure.persistence.jpa;

import com.seoulection.survey.domain.enums.SurveyQuestionKey;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Spring Data JPA 리포지토리(영속성 엔티티 전용, 내부용).
 * 도메인 포트는 {@link SurveyOptionRepositoryImpl}이 이걸 감싸 구현한다.
 */
interface SurveyOptionJpaRepository extends JpaRepository<SurveyOptionJpaEntity, Long> {

    List<SurveyOptionJpaEntity> findByQuestionKey(SurveyQuestionKey questionKey);
}
