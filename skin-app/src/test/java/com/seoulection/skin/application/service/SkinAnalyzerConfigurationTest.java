package com.seoulection.skin.application.service;

import com.seoulection.skin.adapter.out.analyzer.MockSkinAnalyzer;
import com.seoulection.skin.adapter.out.analyzer.ailabtools.AiLabToolsSkinAnalyzer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SkinAnalyzerConfigurationTest {

    private final SkinAnalyzerConfiguration config = new SkinAnalyzerConfiguration();
    private final AiLabToolsSkinAnalyzer aiLabTools = mock(AiLabToolsSkinAnalyzer.class);
    private final MockSkinAnalyzer mockAnalyzer = mock(MockSkinAnalyzer.class);

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T bean) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getObject()).thenReturn(bean);
        return provider;
    }

    @Test
    @DisplayName("★ 주 분석기와 그림자 분석기가 둘 다 ailabtools 여도 된다 — 동기 /analyze 와 비동기 요청은 다른 경로다")
    void shadowMayEqualPrimary() {
        assertThat(config.primarySkinAnalyzer("ailabtools", provider(mockAnalyzer), provider(aiLabTools)))
                .isSameAs(aiLabTools);
        assertThat(config.shadowSkinAnalyzer("ailabtools", provider(aiLabTools))).containsSame(aiLabTools);
    }

    @Test
    @DisplayName("그림자가 none 이거나 비어 있으면 없음")
    void noneMeansNoShadow() {
        assertThat(config.shadowSkinAnalyzer("none", provider(aiLabTools))).isEmpty();
        assertThat(config.shadowSkinAnalyzer("", provider(aiLabTools))).isEmpty();
    }

    @Test
    @DisplayName("모르는 값은 기동 실패 — 오타가 조용히 mock 으로 떨어지지 않게")
    void unknownKindFailsFast() {
        assertThatThrownBy(() -> config.primarySkinAnalyzer("model", provider(mockAnalyzer), provider(aiLabTools)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> config.shadowSkinAnalyzer("model", provider(aiLabTools)))
                .isInstanceOf(IllegalStateException.class);
    }
}
