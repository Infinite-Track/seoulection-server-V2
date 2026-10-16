package com.seoulection.survey.application.port.out;

import com.seoulection.survey.domain.entity.SurveyAnswer;

import java.util.List;

/**
 * 설문 답 저장소 <b>포트</b>. 구현(어댑터)은 {@code infrastructure.persistence.jpa.SurveyAnswerRepositoryImpl}.
 * 도메인·application은 이 포트만 본다(영속 기술 무의존).
 */
public interface SurveyAnswerRepository {

    /**
     * 문항별 upsert({@code userId + questionKey} 자연 키). 이번 호출에 포함된 문항만 최신 답으로 교체되고,
     * 포함되지 않은 다른 문항의 기존 답은 그대로 남는다 — 옛 {@code SurveyResponse}의 "사용자당 1행 통째 교체"와
     * 다른 지점이다. 프론트가 항상 전체 문항을 함께 제출하는 한 결과는 동일하다.
     */
    List<SurveyAnswer> saveAll(Long userId, List<SurveyAnswer> answers);

    /** 사용자가 지금까지 낸 모든 답. 한 번도 제출한 적 없으면 빈 목록. */
    List<SurveyAnswer> findByUserId(Long userId);

    /** 회원 탈퇴 — 이 사용자의 설문 답을 전부 지운다. 멱등. @return 지운 건수 */
    int deleteAllByUserId(Long userId);
}
