package com.seoulection.survey.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

/**
 * Spring Data JPA 리포지토리(영속성 엔티티 전용, 내부용).
 * 도메인 포트는 {@link SurveyOptionRepositoryImpl}이 이걸 감싸 구현한다.
 */
interface SurveyOptionJpaRepository extends JpaRepository<SurveyOptionJpaEntity, Long> {

    List<SurveyOptionJpaEntity> findByQuestionKeyIn(Collection<String> questionKeys);
}
