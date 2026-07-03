package com.seoulection.skin.infrastructure.analyzer.ailabtools;

import com.seoulection.skin.application.dto.result.SkinCategoryReport;
import com.seoulection.skin.domain.enums.SkinCategory;
import com.seoulection.skin.domain.enums.SkinType;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;

/**
 * AILabTools 응답 → {@link SkinCategoryReport} 변환.
 *
 * <p>순수 함수(상태 없음). AILabTools {@code score_info}는 0~100(높을수록 좋음) 정수다.
 * 우리 표준 11지표로 <b>1:1 통과</b>시키며 {@code /100}으로 0~1 건강도만 환산한다
 * ({@code score = value / 100.0}). 지표를 묶거나 파생하지 않는다.
 *
 * <p>제외 필드는 두 종류다: {@code skin_type_score}·{@code pores_type_score}·{@code dark_circle_type_score}는
 * {@link AiLabToolsResponse.ScoreInfo}에 아예 매핑하지 않아 {@code ignoreUnknown}으로 흘려보낸다.
 * {@code total_score}는 ScoreInfo에 파싱은 되지만(필드 {@code total}) 11지표가 아니라 여기서 안 쓸 뿐이다.
 */
@Component
public class AiLabToolsReportMapper {

    public SkinCategoryReport toReport(AiLabToolsResponse response, Instant analyzedAt) {
        var s = response.result().scoreInfo();

        Map<SkinCategory, Double> scores = new EnumMap<>(SkinCategory.class);
        scores.put(SkinCategory.WATER_SCORE, health(s.water()));
        scores.put(SkinCategory.OILY_INTENSITY_SCORE, health(s.oily()));
        scores.put(SkinCategory.PORES_SCORE, health(s.pores()));
        scores.put(SkinCategory.BLACKHEAD_SCORE, health(s.blackhead()));
        scores.put(SkinCategory.ACNE_SCORE, health(s.acne()));
        scores.put(SkinCategory.WRINKLE_SCORE, health(s.wrinkle()));
        scores.put(SkinCategory.DARK_CIRCLE_SCORE, health(s.darkCircle()));
        scores.put(SkinCategory.SENSITIVITY_SCORE, health(s.sensitivity()));
        scores.put(SkinCategory.MELANIN_SCORE, health(s.melanin()));
        scores.put(SkinCategory.ROUGH_SCORE, health(s.rough()));
        scores.put(SkinCategory.RED_SPOT_SCORE, health(s.redSpot()));

        SkinType skinType = mapSkinType(response.result().skinType().skinType());
        return SkinCategoryReport.of(skinType, scores, analyzedAt);
    }

    /** 0~100 정수 점수를 0.0~1.0 건강도로 환산. */
    private double health(int score) {
        return score / 100.0;
    }

    /** AILabTools skin_type 코드 → 도메인 enum (문서 v1.6.2: 0=지성,1=건성,2=중성,3=복합성). */
    private SkinType mapSkinType(int code) {
        return switch (code) {
            case 0 -> SkinType.OILY;
            case 1 -> SkinType.DRY;
            case 2 -> SkinType.NORMAL;
            case 3 -> SkinType.COMBINATION;
            default -> throw new IllegalStateException("알 수 없는 AILabTools skin_type 코드: " + code);
        };
    }
}
