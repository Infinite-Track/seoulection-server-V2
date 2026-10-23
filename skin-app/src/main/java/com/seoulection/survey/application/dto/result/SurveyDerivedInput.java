package com.seoulection.survey.application.dto.result;

import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.service.SkinTypeClassifier;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 설문 답을 추천 계산 입력 형태로 옮긴 결과 — {@link com.seoulection.survey.application.service.SurveyFeatureResolver}의 출력.
 *
 * @param avoidances     AVOIDANCE 문항의 선택 코드. recommendation-server의 하드 필터가 코드 자체를 그대로 쓴다.
 * @param categoryScores 자가진단으로 추정한 특징 점수(예: water_score). 사진 분석 결과와 같은
 *                       키·스케일(0.0~1.0)이라 그대로 병합할 수 있다.
 * @param skinTypeCode   SKIN_TYPE_CHECK 답을 소문자로 바꾼 것. 무응답이면 null. 회원 경로는 사진에서 온
 *                       skinTypeCode를 그대로 쓰므로 지금은 비회원 설문 전용 경로에서만 실제로 쓰인다.
 * @param consistentFeatureKeys 같은 지표의 SCORE 문항 답이 서로 크게 어긋나지 않은 지표. 병합기가 불일치 감쇠를 걸 때 쓴다.
 * @param avoidIngredientGroups AVOID_INGREDIENT 문항의 선택 코드. 성분 그룹 코드({@code AvoidIngredientGroup})와
 *                       같은 값이고, product 쪽이 INCI 이름으로 펼쳐 추천 서버에 넘긴다. 그룹이 아닌 코드(NONE)도
 *                       섞여 있을 수 있다.
 * @param avoidIngredientNames 성분 자동완성에서 이름으로 직접 고른 기피 성분(소문자 INCI 이름).
 * @param modifiers      {@code MODIFIER} 역할 문항의 값(문항 키 → 0.0~1.0). 지표 점수 산식에는 들어가지 않고
 *                       설명·보조 분석용으로만 전달된다 — 선택 문항이 산식을 바꾸면 사용자 간 점수를 비교할 수 없다.
 * @param dermatologistReferral 고른 선택지 중 {@code referDermatologist}가 켜진 것이 하나라도 있으면 true.
 *                       결과 화면이 피부과 진료 안내를 띄운다.
 * @param skinTypeSource {@code skinTypeCode}가 어디서 왔나 — T존·볼·건조감으로 계산(COMPUTED)했는지, 자기 선언으로
 *                       돌아갔는지(SELF_DECLARED). 코드가 null 이면 null. 결과 화면이 "응답을 바탕으로 계산한 타입"이라고
 *                       설명할지 정하는 데 쓴다.
 */
public record SurveyDerivedInput(List<String> avoidances, List<CategoryScore> categoryScores, String skinTypeCode,
                                 Set<String> consistentFeatureKeys, List<String> avoidIngredientGroups,
                                 List<String> avoidIngredientNames, Map<String, Double> modifiers,
                                 boolean dermatologistReferral, SkinTypeClassifier.Source skinTypeSource) {

    /** 출처 없이 만든 입력(옛 호출부·테스트). 코드가 있으면 자기 선언으로 본다. */
    public SurveyDerivedInput(List<String> avoidances, List<CategoryScore> categoryScores, String skinTypeCode,
                              Set<String> consistentFeatureKeys, List<String> avoidIngredientGroups,
                              List<String> avoidIngredientNames, Map<String, Double> modifiers,
                              boolean dermatologistReferral) {
        this(avoidances, categoryScores, skinTypeCode, consistentFeatureKeys, avoidIngredientGroups,
                avoidIngredientNames, modifiers, dermatologistReferral,
                skinTypeCode == null ? null : SkinTypeClassifier.Source.SELF_DECLARED);
    }

    public SurveyDerivedInput(List<String> avoidances, List<CategoryScore> categoryScores, String skinTypeCode,
                              Set<String> consistentFeatureKeys, List<String> avoidIngredientGroups,
                              List<String> avoidIngredientNames) {
        this(avoidances, categoryScores, skinTypeCode, consistentFeatureKeys, avoidIngredientGroups,
                avoidIngredientNames, Map.of(), false);
    }

    public SurveyDerivedInput(List<String> avoidances, List<CategoryScore> categoryScores, String skinTypeCode,
                              Set<String> consistentFeatureKeys) {
        this(avoidances, categoryScores, skinTypeCode, consistentFeatureKeys, List.of(), List.of());
    }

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
