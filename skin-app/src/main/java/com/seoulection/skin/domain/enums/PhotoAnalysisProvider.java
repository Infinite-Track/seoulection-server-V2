package com.seoulection.skin.domain.enums;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 사진 분석기(리포트의 {@code provider} 꼬리표)와, 그 분석기가 <b>사진으로 믿고 쓰는 지표</b>.
 *
 * <p>이 목록이 세 곳의 기준이다 — 하나만 바꾸면 셋이 같이 따라온다.
 * <ul>
 *   <li>응답의 {@code trustedCategoryKeys}: 결과 화면이 "사진으로 잰 지표"를 표시하고,</li>
 *   <li>프론트가 사진이 있는 사용자에게 이 지표의 설문 문항({@code featureKey} 가 목록에 있는 {@code PHOTO_SUBSTITUTE})을 묻지 않고,</li>
 *   <li>비회원 사진 추천이 이 지표만 사진 값으로 쓴다.</li>
 * </ul>
 *
 * <p>목록 밖의 사진 값은 쓰지 않는다. AILabTools 가 주는 수분·유분·거칠기·민감(CORE)은
 * {@code SkinScoreCombiner} 가 설문 값으로만 채우고, 자체 모델은 애초에 세 지표만 만든다({@code ModelReportMapper}).
 *
 * <p>자체 모델의 목록은 <b>매퍼가 만드는 지표와 같아야 한다</b> — 모델이 새 지표를 내면 매퍼와 여기를 같이 고친다
 * (매퍼 테스트가 둘이 같은지 확인한다).
 */
public enum PhotoAnalysisProvider {

    MOCK("mock", List.of(
            SkinCategory.PORES_SCORE, SkinCategory.BLACKHEAD_SCORE, SkinCategory.MELANIN_SCORE,
            SkinCategory.ACNE_SCORE, SkinCategory.RED_SPOT_SCORE, SkinCategory.WRINKLE_SCORE)),
    AILABTOOLS("ailabtools", List.of(
            SkinCategory.PORES_SCORE, SkinCategory.BLACKHEAD_SCORE, SkinCategory.MELANIN_SCORE,
            SkinCategory.ACNE_SCORE, SkinCategory.RED_SPOT_SCORE, SkinCategory.WRINKLE_SCORE)),
    MODEL("model", List.of(
            SkinCategory.PORES_SCORE, SkinCategory.WRINKLE_SCORE, SkinCategory.MELANIN_SCORE));

    private final String code;
    private final List<String> trustedCategoryKeys;

    PhotoAnalysisProvider(String code, List<SkinCategory> trusted) {
        this.code = code;
        this.trustedCategoryKeys = trusted.stream().map(SkinCategory::key).toList();
    }

    public String code() {
        return code;
    }

    public List<String> trustedCategoryKeys() {
        return trustedCategoryKeys;
    }

    public static Optional<PhotoAnalysisProvider> fromCode(String code) {
        return Arrays.stream(values()).filter(p -> p.code.equals(code)).findFirst();
    }

    /**
     * 이 분석기가 믿는 지표 가운데 실제로 들어온 것만, 목록 순서대로. 모르는 분석기면 빈 목록 — 사진 지표를 하나도 믿지 않는다.
     */
    public static List<String> trustedAmong(String providerCode, Collection<String> presentKeys) {
        Set<String> present = Set.copyOf(presentKeys);
        return fromCode(providerCode)
                .map(p -> p.trustedCategoryKeys.stream().filter(present::contains).toList())
                .orElse(List.of());
    }
}
