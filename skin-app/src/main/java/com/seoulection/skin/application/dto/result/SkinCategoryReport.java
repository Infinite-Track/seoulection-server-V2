package com.seoulection.skin.application.dto.result;

import com.seoulection.skin.domain.enums.SkinCategory;
import com.seoulection.skin.domain.enums.SkinType;
import com.seoulection.skin.domain.vo.CategoryScore;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 사진 분석기가 돌려주는 가공 결과 — 표준 지표 출력. application이 소유하는 result DTO.
 *
 * <p>점수는 모두 0.0~1.0 건강도(높을수록 좋음). 매칭 시점엔 {@code need = 1 - score}로 뒤집어 쓴다.
 * 분석기가 주는 지표만 담는다 — 10개가 아니어도 된다(자체 모델은 모공·주름·색소 셋). 설문 병합·핵심 고민 선정은
 * 저장된 리포트를 읽는 쪽({@code SkinScoreCombiner}, {@link SkinAnalysisReportResult})이 한다.
 *
 * @param skinType   분석기가 판정한 피부 타입. 주지 않는 분석기는 {@code null}.
 * @param categories 지표 점수 ({@link SkinCategory} 선언 순서)
 * @param analyzedAt 분석 시각
 */
public record SkinCategoryReport(
        SkinType skinType,
        List<CategoryScore> categories,
        Instant analyzedAt
) {

    public SkinCategoryReport {
        Objects.requireNonNull(categories, "categories");
        if (categories.isEmpty()) {
            throw new IllegalArgumentException("지표가 하나도 없는 분석 결과");
        }
    }

    /** 지표 점수 맵에서 리포트를 조립한다. enum 선언 순서로 채우고, 맵에 없는 지표는 건너뛴다. */
    public static SkinCategoryReport of(SkinType skinType,
                                        Map<SkinCategory, Double> scores,
                                        Instant analyzedAt) {
        List<CategoryScore> categories = Arrays.stream(SkinCategory.values())
                .filter(scores::containsKey)
                .map(c -> new CategoryScore(c.key(), scores.get(c)))
                .toList();
        return new SkinCategoryReport(skinType, categories, analyzedAt);
    }

    public String skinTypeCode() {
        return skinType == null ? null : skinType.code();
    }
}
