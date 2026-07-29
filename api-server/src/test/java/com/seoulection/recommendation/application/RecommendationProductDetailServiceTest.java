package com.seoulection.recommendation.application;

import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductEfficacyEffect;
import com.seoulection.product.domain.entity.ProductInciAnalysis;
import com.seoulection.product.domain.entity.ProductInciIngredients;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import com.seoulection.product.domain.repository.ProductInciAnalysisRepository;
import com.seoulection.product.domain.vo.ProductUrl;
import com.seoulection.recommendation.application.dto.RecommendationProductDetailResult;
import com.seoulection.recommendation.domain.entity.RecommendationBatch;
import com.seoulection.recommendation.domain.entity.RecommendationItem;
import com.seoulection.recommendation.domain.repository.RecommendationHistoryRepository;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.repository.SkinReportRepository;
import com.seoulection.skin.domain.vo.CategoryScore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class RecommendationProductDetailServiceTest {

    private static final UUID BATCH_ID =
            UUID.fromString("550e8400-e29b-41d4-a716-446655440000");

    @Mock
    RecommendationHistoryRepository recommendationRepository;

    @Mock
    ProductCatalogRepository productCatalogRepository;

    @Mock
    ProductInciAnalysisRepository inciAnalysisRepository;

    @Mock
    SkinReportRepository skinReportRepository;

    RecommendationProductDetailService service;

    @BeforeEach
    void setUp() {
        service = new RecommendationProductDetailService(
                recommendationRepository,
                productCatalogRepository,
                inciAnalysisRepository,
                skinReportRepository
        );
    }

    @Test
    @DisplayName("추천 기여 feature를 연결된 INCI 효능과 성분으로 조합한다")
    void getDetail() {
        RecommendationItem item = new RecommendationItem(
                1L,
                BATCH_ID,
                "product-1",
                1,
                "brand",
                "moisturizers",
                new BigDecimal("0.920"),
                new BigDecimal("0.080"),
                List.of("water"),
                Map.of(
                        "feature_contributions",
                        List.of(Map.of(
                                "feature", "water",
                                "contribution", 0.78,
                                "targets", List.of("hydration")
                        ))
                )
        );
        ProductCatalog product = new ProductCatalog(
                "product-1",
                "calming cream",
                "brand",
                "moisturizers",
                "https://image",
                0L,
                BigDecimal.ZERO,
                null,
                new ProductUrl("https://shop.example/product-1", "shop.example")
        );
        ProductInciAnalysis analysis = new ProductInciAnalysis(
                "product-1",
                new ProductInciIngredients(
                        List.of("Water", "Glycerin"),
                        List.of()
                ),
                List.of(
                        new ProductEfficacyEffect(
                                "hydration",
                                1,
                                List.of("GLYCERIN"),
                                "strong",
                                "rct"
                        ),
                        new ProductEfficacyEffect(
                                "barrier_repair",
                                1,
                                List.of("GLYCERIN"),
                                "moderate",
                                "rct"
                        )
                ),
                new BigDecimal("8.00"),
                new BigDecimal("0.9500"),
                "official_site",
                1,
                Instant.parse("2026-07-19T07:28:17.238Z")
        );
        RecommendationBatch batch = new RecommendationBatch(
                BATCH_ID,
                7L,
                11L,
                "v2",
                Instant.parse("2026-07-19T07:30:00Z")
        );
        SkinReport skinReport = new SkinReport(
                11L,
                7L,
                "raw-1",
                "건성",
                "dry",
                List.of(new CategoryScore("water_score", "수분", 0.40)),
                List.of("water_score"),
                Instant.parse("2026-07-19T07:20:00Z")
        );

        given(recommendationRepository.findOwnedBatch(BATCH_ID, 7L))
                .willReturn(Optional.of(batch));
        given(recommendationRepository.findOwnedItem(
                BATCH_ID,
                7L,
                "product-1"
        )).willReturn(Optional.of(item));
        given(skinReportRepository.findById(11L))
                .willReturn(Optional.of(skinReport));
        given(productCatalogRepository.findById(any()))
                .willReturn(Optional.of(product));
        given(inciAnalysisRepository.findByProductId(any()))
                .willReturn(Optional.of(analysis));

        RecommendationProductDetailResult result =
                service.getDetail(7L, BATCH_ID, "product-1");

        assertThat(result.finalScore()).isEqualByComparingTo("0.920");
        assertThat(result.url()).isEqualTo("https://shop.example/product-1");
        assertThat(result.domain()).isEqualTo("shop.example");
        assertThat(result.topFeatures()).hasSize(1);
        assertThat(result.topFeatures().get(0).skinScore()).isEqualTo(0.40);
        assertThat(result.topFeatures().get(0).contribution()).isEqualTo(0.78);
        assertThat(result.topFeatures().get(0).effects())
                .extracting(RecommendationProductDetailResult.Effect::target)
                .containsExactly("hydration");
        assertThat(result.topFeatures().get(0).effects().get(0)
                .contributingIngredients()).containsExactly("GLYCERIN");
        assertThat(result.ingredients().declared())
                .containsExactly("Water", "Glycerin");

        then(recommendationRepository).should()
                .findOwnedItem(BATCH_ID, 7L, "product-1");
        then(skinReportRepository).should().findById(11L);
    }
}
