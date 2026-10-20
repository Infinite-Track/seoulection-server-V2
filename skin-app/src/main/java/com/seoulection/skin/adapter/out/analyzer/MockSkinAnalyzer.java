package com.seoulection.skin.adapter.out.analyzer;

import com.seoulection.skin.application.port.out.SkinAnalyzer;
import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;
import com.seoulection.skin.application.dto.result.SkinCategoryReport;
import com.seoulection.skin.domain.enums.PhotoAnalysisProvider;
import com.seoulection.skin.domain.enums.SkinCategory;
import com.seoulection.skin.domain.enums.SkinType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

/**
 * 외부 API 없이 동작하는 가짜 분석기 (단계 1 MVP).
 *
 * <p>실제 분석은 하지 않지만, 같은 이미지엔 항상 같은 결과가 나오도록 이미지 바이트로 시드를 만들어
 * 11지표 점수(0.0~1.0)를 생성한다. 덕분에 데모/테스트가 안정적이고, 이미지가 다르면 결과도 달라진다.
 * 시드는 <b>정면 사진만</b>으로 만든다 — 측면 유무와 상관없이 같은 정면이면 같은 결과라, 1장·3장 요청을
 * 나란히 비교하기 쉽다.
 * 운영은 {@code SKIN_ANALYZER=ailabtools} 로 {@link com.seoulection.skin.adapter.out.analyzer.ailabtools.AiLabToolsSkinAnalyzer}를 쓴다
 * (선택은 {@code SkinAnalyzerConfiguration}).
 */
@Service
// 주 분석기나 비회원 분석기 어느 쪽이든 mock 이면 뜬다(둘 다 기본값이 mock).
@ConditionalOnExpression("'${skin.analyzer:mock}' == 'mock' or '${skin.guest-analyzer:mock}' == 'mock'")
public class MockSkinAnalyzer implements SkinAnalyzer {

    @Override
    public SkinAnalysisResult analyze(SkinImageSet images) {
        Random random = new Random(seedFrom(images.front()));

        Map<SkinCategory, Double> scores = new EnumMap<>(SkinCategory.class);
        for (SkinCategory category : SkinCategory.values()) {
            scores.put(category, (40 + random.nextInt(56)) / 100.0); // 0.40~0.95
        }

        SkinType skinType = inferSkinType(scores);
        Instant analyzedAt = Instant.now();
        SkinCategoryReport report = SkinCategoryReport.of(skinType, scores, analyzedAt);
        // Mock은 외부 호출이 없어 보관할 원본이 없다 → rawResponse=null (서비스가 저장을 건너뜀).
        return new SkinAnalysisResult(report, PhotoAnalysisProvider.MOCK.code(), analyzedAt, null);
    }

    /** 이미지 내용에서 결정적(deterministic) 시드 생성 — 같은 사진 = 같은 결과. */
    private long seedFrom(byte[] imageData) {
        if (imageData == null || imageData.length == 0) {
            return 0L;
        }
        return Arrays.hashCode(imageData) & 0xFFFFFFFFL;
    }

    /**
     * 수분·유분 점수로 대표 피부 타입을 추정. (Mock 데모용 휴리스틱 — 임상 근거 아님)
     * 점수는 건강도라 낮을수록 문제: 수분 낮음=건성 경향, 유분 낮음=지성 경향.
     */
    private SkinType inferSkinType(Map<SkinCategory, Double> scores) {
        double water = scores.get(SkinCategory.WATER_SCORE);
        double oily = scores.get(SkinCategory.OILY_INTENSITY_SCORE);

        if (water < 0.55 && oily < 0.55) {
            return SkinType.DRY;
        }
        if (oily < 0.40) {
            return SkinType.OILY;
        }
        if (Math.abs(water - oily) >= 0.25) {
            return SkinType.COMBINATION;
        }
        return SkinType.NORMAL;
    }
}
