package com.seoulection.survey.application.dto.result;

import com.seoulection.skin.domain.vo.CategoryScore;

import java.util.List;
import java.util.Set;

/**
 * 설문 답을 추천 계산 입력 형태로 옮긴 결과 — {@link com.seoulection.survey.application.SurveyFeatureResolver}의 출력.
 *
 * @param avoidances     AVOIDANCE 문항의 선택 코드. recommendation-server의 하드 필터가 코드 자체를 그대로 쓴다.
 * @param categoryScores 자가진단으로 추정한 특징 점수(예: water_score). 사진 분석 결과와 같은
 *                       키·스케일(0.0~1.0)이라 그대로 병합할 수 있다.
 * @param skinTypeCode   SKIN_TYPE_CHECK 답을 소문자로 바꾼 것. 무응답이면 null. 회원 경로는 사진에서 온
 *                       skinTypeCode를 그대로 쓰므로 지금은 비회원 설문 전용 경로에서만 실제로 쓰인다.
 */
public record SurveyDerivedInput(List<String> avoidances, List<CategoryScore> categoryScores, String skinTypeCode,
                                 Set<String> consistentFeatureKeys) {

    public SurveyDerivedInput(List<String> avoidances, List<CategoryScore> categoryScores, String skinTypeCode) {
        this(avoidances, categoryScores, skinTypeCode,
                categoryScores.stream().map(CategoryScore::key).collect(java.util.stream.Collectors.toUnmodifiableSet()));
    }

    public static SurveyDerivedInput of(List<String> avoidances, List<CategoryScore> categoryScores) {
        return new SurveyDerivedInput(avoidances, categoryScores, null);
    }

    public boolean isConsistent(String featureKey) {
        return consistentFeatureKeys.contains(featureKey);
    }
}
