package com.seoulection.survey.domain.repository;

import com.seoulection.survey.domain.entity.SurveyResponse;

import java.util.Optional;

/**
 * 설문 응답 저장소 <b>포트</b>. 구현(어댑터)은 {@code infrastructure.persistence.jpa.SurveyResponseRepositoryImpl}.
 * 도메인·application은 이 포트만 본다(영속 기술 무의존).
 */
public interface SurveyResponseRepository {

    /** 사용자당 1건 upsert({@code userId} 자연 키). 재제출은 이전 응답을 원자적으로 교체한다. */
    SurveyResponse save(SurveyResponse response);

    Optional<SurveyResponse> findByUserId(Long userId);
}
