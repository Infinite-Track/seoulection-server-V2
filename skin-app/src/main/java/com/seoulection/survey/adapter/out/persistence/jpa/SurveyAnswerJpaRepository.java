package com.seoulection.survey.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * Spring Data JPA 리포지토리(영속성 엔티티 전용, 내부용).
 * 도메인 포트 {@code SurveyAnswerRepository}는 {@link SurveyAnswerRepositoryImpl}이 이걸 감싸 구현한다.
 */
interface SurveyAnswerJpaRepository extends JpaRepository<SurveyAnswerJpaEntity, Long> {

    List<SurveyAnswerJpaEntity> findByUserId(Long userId);

    @Modifying
    @Query("delete from SurveyAnswerJpaEntity answer where answer.userId = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
