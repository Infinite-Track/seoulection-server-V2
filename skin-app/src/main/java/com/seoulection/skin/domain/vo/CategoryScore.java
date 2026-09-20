package com.seoulection.skin.domain.vo;

/**
 * 카테고리 점수 한 줄 (값 객체). 응답 dto({@code SkinCategoryReport})의 항목이자
 * entity({@code SkinReport})의 저장 항목으로 둘이 공유한다.
 *
 * <p>양쪽에 같은 모양을 따로 두면 중복이라, 공유되는 "값"은 의존의 중심인 도메인 쪽({@code vo})에
 * 한 번만 둔다. dto→vo, entity→vo 단방향이라 패키지 사이클이 없다.
 *
 * @param key   지표 안정 키(= AILabTools score_info 필드명, 예: "water_score")
 * @param label 사용자 노출 한글 표기(예: "수분")
 * @param score 0.0~1.0 건강도(높을수록 좋음)
 * @param level 혼합 점수와 항목별 분포 경계로 판정한 good/okay/bad. 사진 원본에는 null이다.
 */
public record CategoryScore(String key, String label, double score, String level) {
    public CategoryScore(String key, String label, double score) {
        this(key, label, score, null);
    }
}
