package com.seoulection.skin.domain.vo;

/**
 * 지표 점수 한 줄 (값 객체). 리포트({@code SkinReport.categories})에 jsonb 로 저장되는 항목이자,
 * 설문 리졸버·병합기가 주고받는 항목이다.
 *
 * <p>사용자 노출용 표기(label)는 여기 없다 — {@link com.seoulection.skin.domain.enums.SkinCategory} 가 key 로 만들며,
 * 응답 DTO({@code SkinCategoryResult})가 그때 붙인다. 저장해 두면 표기를 바꿀 때 옛 행이 옛 글자를 들고 있게 된다.
 *
 * @param key   지표 안정 키(= {@code skin_score_policy.feature_key}, 예: "water_score")
 * @param score 0.0~1.0 건강도(높을수록 좋음)
 * @param level 혼합 점수와 항목별 분포 경계로 판정한 good/okay/bad. 사진 원본에는 null이다.
 */
public record CategoryScore(String key, double score, String level) {
    public CategoryScore(String key, double score) {
        this(key, score, null);
    }
}
