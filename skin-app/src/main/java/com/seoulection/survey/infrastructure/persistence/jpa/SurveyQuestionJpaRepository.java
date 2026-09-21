package com.seoulection.survey.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Spring Data JPA 리포지토리(영속성 엔티티 전용, 내부용). */
interface SurveyQuestionJpaRepository extends JpaRepository<SurveyQuestionJpaEntity, String> {

    /**
     * sort_order가 같으면 문항 키 순이다. 시드는 기존 행을 덮어쓰지 않아 뒤늦게 추가된 문항이 기존 문항과
     * 같은 순번을 가질 수 있는데, 그때 요청마다 순서가 바뀌면 안 된다.
     */
    List<SurveyQuestionJpaEntity> findAllByOrderBySortOrderAscQuestionKeyAsc();
}
