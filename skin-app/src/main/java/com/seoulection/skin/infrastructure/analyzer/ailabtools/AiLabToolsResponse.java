package com.seoulection.skin.infrastructure.analyzer.ailabtools;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * AILabTools "Skin Analyze Pro" 응답 중 **우리가 사용하는 필드만** 모델링한다.
 * 나머지 수십 개 필드(부위별 주름/모공 좌표 등)는 {@code ignoreUnknown}으로 흘려보낸다.
 *
 * <p>핵심은 {@code result.score_info} — AILabTools가 이미 0~100 점수(높을수록 좋음)를 계산해 준다.
 * 우리는 이걸 그대로 {@code SkinCategoryReport}로 옮긴다.
 *
 * <p>스케일 출처: AILabTools Skin Analyze Pro API v1.6.2 문서
 * (skin_type 0=지성/1=건성/2=중성/3=복합성, score_info 0~100 higher-is-better).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AiLabToolsResponse(
        @JsonProperty("error_code") int errorCode,
        @JsonProperty("error_detail") ErrorDetail errorDetail,
        Result result
) {

    /** error_code != 0 일 때 실패 사유가 담긴다. 성공(0) 시엔 빈 값들. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ErrorDetail(
            @JsonProperty("status_code") int statusCode,
            String code,
            @JsonProperty("code_message") String codeMessage,
            String message
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Result(
            @JsonProperty("skin_age") SkinAge skinAge,
            @JsonProperty("skin_type") SkinTypeResult skinType,
            @JsonProperty("score_info") ScoreInfo scoreInfo
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SkinAge(int value) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SkinTypeResult(@JsonProperty("skin_type") int skinType) {
    }

    /** 모두 0~100, 높을수록 건강한 피부. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ScoreInfo(
            @JsonProperty("water_score") int water,
            @JsonProperty("oily_intensity_score") int oily,
            @JsonProperty("pores_score") int pores,
            @JsonProperty("blackhead_score") int blackhead,
            @JsonProperty("acne_score") int acne,
            @JsonProperty("wrinkle_score") int wrinkle,
            @JsonProperty("dark_circle_score") int darkCircle,
            @JsonProperty("sensitivity_score") int sensitivity,
            @JsonProperty("melanin_score") int melanin,
            @JsonProperty("rough_score") int rough,
            @JsonProperty("red_spot_score") int redSpot,
            @JsonProperty("total_score") int total
    ) {
    }
}
