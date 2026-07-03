package com.seoulection.skin.application.dto.result;

import com.seoulection.skin.domain.enums.SkinCategory;
import com.seoulection.skin.domain.enums.SkinType;
import com.seoulection.skin.domain.vo.CategoryScore;

import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 셀카 분석 결과 리포트 — 11지표 표준 출력. application이 소유하는 result DTO.
 *
 * <p>점수는 모두 0.0~1.0 건강도(높을수록 좋음). 매칭 시점엔 {@code need = 1 - score}로 뒤집어 쓴다.
 * 안정적 영문 key와 {@code analyzedAt}을 함께 노출해 "저장-준비된" 계약을 유지한다.
 * 카테고리 항목 타입 {@link CategoryScore}는 영속 entity({@code SkinReport})와 공유한다(중복 제거).
 *
 * <p>컨트롤러가 이 타입을 그대로 응답 바디로 반환한다(presentation → application 의존은 허용).
 *
 * @param skinType     피부 타입 한글 표기 (예: "중성")
 * @param skinTypeCode 피부 타입 머신 코드 (예: "normal") — 프론트/추천 도메인 매칭용 안정 키
 * @param categories   11개 지표 점수 (enum 선언 순서)
 * @param topConcerns  점수가 낮은 순으로 뽑은 핵심 고민 Top 3 (카테고리 key 목록)
 * @param analyzedAt   분석 시각 (추후 이력 저장 대비)
 */
public record SkinCategoryReport(
        String skinType,
        String skinTypeCode,
        List<CategoryScore> categories,
        List<String> topConcerns,
        Instant analyzedAt
) {

    /**
     * 지표 점수 맵에서 리포트를 조립한다.
     *
     * <p>categories는 enum 선언 순서로 채우고, topConcerns는 점수가 낮은 순 3개를 뽑는다.
     *
     * @param scores 지표별 점수(0.0~1.0). 11개 모두 채워져 있어야 한다.
     */
    public static SkinCategoryReport of(SkinType skinType,
                                        Map<SkinCategory, Double> scores,
                                        Instant analyzedAt) {
        List<CategoryScore> categories = Arrays.stream(SkinCategory.values())
                .map(c -> new CategoryScore(
                        c.key(),
                        c.label(),
                        requireScore(scores, c)))
                .toList();

        List<String> topConcerns = Arrays.stream(SkinCategory.values())
                // 1순위: 점수 낮은 순 / 2순위(동점): enum 선언 순서.
                // TODO(추천 시스템 도입 시): enum 순서 tie-breaker는 임시 규칙(결정성 확보용)이다.
                //   추천 도메인을 붙일 때 "어떤 고민을 먼저 보여줄지"의 실제 임상 우선순위로 교체할 것.
                .sorted(Comparator.comparingDouble((SkinCategory c) -> requireScore(scores, c))
                        .thenComparing(Comparator.naturalOrder()))
                .limit(3)
                .map(SkinCategory::key)
                .toList();

        return new SkinCategoryReport(skinType.displayName(), skinType.code(), categories, topConcerns, analyzedAt);
    }

    private static double requireScore(Map<SkinCategory, Double> scores, SkinCategory category) {
        Double score = scores.get(category);
        if (score == null) {
            throw new IllegalArgumentException("카테고리 점수 누락: " + category);
        }
        return score;
    }
}
