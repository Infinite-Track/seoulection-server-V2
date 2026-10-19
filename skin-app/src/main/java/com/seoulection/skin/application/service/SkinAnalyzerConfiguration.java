package com.seoulection.skin.application.service;

import com.seoulection.skin.adapter.out.analyzer.MockSkinAnalyzer;
import com.seoulection.skin.adapter.out.analyzer.ailabtools.AiLabToolsSkinAnalyzer;
import com.seoulection.skin.application.port.out.SkinAnalyzer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.util.Optional;

/**
 * 어느 분석기를 쓸지 — 환경변수 두 개로 고른다.
 * <ul>
 *   <li>{@code SKIN_ANALYZER}(기본 {@code mock}): 동기 {@code /analyze} 의 <b>주 분석기</b>. 리포트를 만든다.
 *       {@code mock} / {@code ailabtools}.</li>
 *   <li>{@code SKIN_SHADOW_ANALYZER}(기본 {@code none}): 비동기 요청에서 비교용으로 한 번 더 부르는 <b>그림자 분석기</b>.
 *       원문만 Mongo 에 남긴다. {@code none} / {@code ailabtools}.</li>
 * </ul>
 * 자체 모델은 여기 없다 — Kafka 워커라서 {@code SkinAnalyzer} 포트(동기 호출)로 들어오지 않는다.
 *
 * <p>분석기 빈 자체는 조건부로 뜬다({@code AiLabToolsSkinAnalyzer} 는 주 또는 그림자 어느 쪽이든 ailabtools 일 때).
 * 주 분석기는 {@code @Primary} 로 표시해 {@code SkinAnalyzer} 를 그냥 주입받는 곳이 그걸 받게 한다.
 */
@Configuration
class SkinAnalyzerConfiguration {

    static final String SHADOW_ANALYZER = "shadowSkinAnalyzer";

    @Bean
    @Primary
    SkinAnalyzer primarySkinAnalyzer(@Value("${skin.analyzer:mock}") String kind,
                                     ObjectProvider<MockSkinAnalyzer> mock,
                                     ObjectProvider<AiLabToolsSkinAnalyzer> aiLabTools) {
        return switch (kind) {
            case "mock" -> mock.getObject();
            case "ailabtools" -> aiLabTools.getObject();
            default -> throw new IllegalStateException(
                    "skin.analyzer(SKIN_ANALYZER) 는 mock / ailabtools 중 하나여야 한다: " + kind);
        };
    }

    @Bean(SHADOW_ANALYZER)
    Optional<SkinAnalyzer> shadowSkinAnalyzer(@Value("${skin.shadow-analyzer:none}") String kind,
                                              @Value("${skin.analyzer:mock}") String primaryKind,
                                              ObjectProvider<AiLabToolsSkinAnalyzer> aiLabTools) {
        if ("none".equals(kind) || kind.isBlank()) {
            return Optional.empty();
        }
        if (kind.equals(primaryKind)) {
            throw new IllegalStateException("주 분석기와 같은 분석기를 그림자로 둘 수 없다: " + kind);
        }
        return switch (kind) {
            case "ailabtools" -> Optional.of(aiLabTools.getObject());
            default -> throw new IllegalStateException(
                    "skin.shadow-analyzer(SKIN_SHADOW_ANALYZER) 는 none / ailabtools 중 하나여야 한다: " + kind);
        };
    }
}
