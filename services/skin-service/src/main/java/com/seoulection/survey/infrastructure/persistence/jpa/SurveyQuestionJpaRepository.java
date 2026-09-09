package com.seoulection.survey.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Spring Data JPA 리포지토리(영속성 엔티티 전용, 내부용). */
interface SurveyQuestionJpaRepository extends JpaRepository<SurveyQuestionJpaEntity, String> {

    List<SurveyQuestionJpaEntity> findAllByOrderBySortOrderAsc();
}
