package com.seoulection.product.application.service;

import com.seoulection.common.ratelimit.RateLimitExceededException;
import com.seoulection.common.ratelimit.RateLimiter;
import com.seoulection.product.application.client.RecommendationClient;
import com.seoulection.product.application.ProductCatalogCursorCodec;
import com.seoulection.product.application.dto.ProductCatalogSliceResult;
import com.seoulection.product.application.dto.ProductDetailResult;
import com.seoulection.product.application.dto.ProductRecommendResult;
import com.seoulection.product.application.dto.ProductScoreResult;
import com.seoulection.product.application.dto.RecommendationRequest;
import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import com.seoulection.product.domain.vo.ProductCatalogCursor;
import com.seoulection.product.domain.vo.ProductId;
import com.seoulection.product.domain.vo.ProductCatalogSearchCondition;
import com.seoulection.product.domain.vo.ProductCatalogSort;
import com.seoulection.product.domain.vo.ProductUrl;
import com.seoulection.product.infrastructure.persistence.jpa.ProductReviewJpaRepository;
import com.seoulection.product.infrastructure.persistence.jpa.YoutuberReviewJpaRepository;
import com.seoulection.product.domain.repository.ProductInciAnalysisRepository;
import com.seoulection.recommendation.application.RecommendationHistoryService;
import com.seoulection.recommendation.domain.entity.RecommendationItem;
import com.seoulection.skin.domain.entity.PhotoQualityPolicy;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.repository.PhotoQualityPolicyRepository;
import com.seoulection.skin.domain.repository.SkinReportRepository;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.SurveyFeatureResolver;
import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @BeforeEach
    void setUpRateLimitConfig() {
        // @Value 필드는 @InjectMocks가 못 채운다 — 실제 Spring 컨텍스트가 아니라서.
        // 값 자체는 아래 테스트들이 any()/anyInt()로 매칭하므로 의미는 없고, NPE만 막으면 된다.
        ReflectionTestUtils.setField(productService, "guestRecommendLimit", 20);
        ReflectionTestUtils.setField(productService, "guestRecommendWindow", Duration.ofDays(1));
    }

    @Mock
    SkinReportRepository skinReportRepository;

    @Mock
    RecommendationClient recommendationClient;

    @Mock
    ProductCatalogRepository productCatalogRepository;

    @Mock
    RecommendationHistoryService recommendationHistoryService;

    @Mock
    ProductCatalogCursorCodec productCatalogCursorCodec;

    @Mock
    SurveyFeatureResolver surveyFeatureResolver;

    @Mock
    RateLimiter rateLimiter;

    @Mock
    PhotoQualityPolicyRepository photoQualityPolicyRepository;

    @Mock
    ProductReviewJpaRepository productReviewJpaRepository;

    @Mock
    YoutuberReviewJpaRepository youtuberReviewJpaRepository;

    @Mock
    ProductInciAnalysisRepository productInciAnalysisRepository;

    @InjectMocks
    ProductService productService;

    private static ProductScoreResult scored(String productId, String category) {
        return new ProductScoreResult(
                productId, productId + " name", "P.CALM", category, "treatments", "https://image",
                0.9, 0.8, 1.0, 0.7, 0.6, 0.5, 0.1,
                false, List.of(), List.of("water"), List.of(), null
        );
    }

    private static RecommendationItem persisted(Long id, String productId, int rank) {
        return new RecommendationItem(
                id, 7L, 11L, "v1", Instant.parse("2026-07-17T00:00:00Z"),
                productId, rank, "P.CALM", "Serum",
                new BigDecimal("0.900"), new BigDecimal("0.100"),
                List.of("water"), java.util.Map.of()
        );
    }

    @Test
    @DisplayName("상품 기본 목록과 검색 조건을 페이지 단위로 조회한다")
    void getProducts() {
        ProductCatalogSummary first = new ProductCatalogSummary(
                "product-1",
                "calming serum",
                "Serum",
                "P.CALM",
                "https://image/product-1.jpg",
                25L,
                new BigDecimal("0.24000"),
                new BigDecimal("19.99")
        );
        ProductCatalogSummary second = new ProductCatalogSummary(
                "product-2", "calming ampoule", "Serum", "P.CALM",
                null, 10L, new BigDecimal("0.10000"), new BigDecimal("24.99")
        );
        ProductCatalogSummary extra = new ProductCatalogSummary(
                "product-3", "calming toner", "Serum", "P.CALM",
                null, 5L, BigDecimal.ZERO, new BigDecimal("9.90")
        );
        ProductCatalogCursor cursor = new ProductCatalogCursor("product-0");
        given(productCatalogCursorCodec.decode("cursor-value")).willReturn(cursor);
        given(productCatalogRepository.search(
                new ProductCatalogSearchCondition("calming", "P.CALM", "Serum"),
                ProductCatalogSort.DEFAULT,
                cursor,
                3
        )).willReturn(List.of(first, second, extra));
        given(productCatalogCursorCodec.encode(new ProductCatalogCursor("product-2")))
                .willReturn("next-value");

        ProductCatalogSliceResult result = productService.getProducts(
                "  calming  ",
                "  P.CALM  ",
                "  Serum  ",
                null,
                "cursor-value",
                2
        );

        assertThat(result.items()).hasSize(2);
        assertThat(result.items().get(0).productName()).isEqualTo("calming serum");
        assertThat(result.nextCursor()).isEqualTo("next-value");
        assertThat(result.hasNext()).isTrue();
    }

    @Test
    @DisplayName("상품 목록 크기는 최대 50개까지만 허용한다")
    void getProducts_invalidSize() {
        assertThatThrownBy(() -> productService.getProducts(null, null, null, null, null, 51))
                .isInstanceOf(ProductException.class)
                .extracting(error -> ((ProductException) error).reason())
                .isEqualTo(ProductException.Reason.INVALID_PRODUCT_QUERY);

        then(productCatalogRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("추천 요청은 상품 분류 하나로 나가고, 결과는 평면 목록으로 유저 이력에 저장된다")
    void recommend_recordsHistory() {
        SkinReport skinReport = new SkinReport(
                11L, 7L, "raw-id", "중성", "normal",
                List.of(new CategoryScore("acne_score", "여드름", 0.8)), List.of(),
                Instant.parse("2026-07-17T00:00:00Z"), null
        );
        given(skinReportRepository.findById(11L)).willReturn(Optional.of(skinReport));
        given(surveyFeatureResolver.resolve(7L)).willReturn(SurveyDerivedInput.of(
                List.of("PREGNANT"),
                List.of(new CategoryScore("water_score", "수분", 0.5))
        ));
        given(photoQualityPolicyRepository.find()).willReturn(new PhotoQualityPolicy(0.7));
        given(recommendationClient.recommend(any()))
                .willReturn(new ProductRecommendResult(7L, "v1", List.of()));

        ProductRecommendResult result = productService.recommend(
                7L, 11L, 5, "v1", "treatments"
        );

        ArgumentCaptor<RecommendationRequest> requestCaptor =
                ArgumentCaptor.forClass(RecommendationRequest.class);
        then(recommendationClient).should().recommend(requestCaptor.capture());

        assertThat(requestCaptor.getValue().algorithm()).isEqualTo("v1");
        assertThat(requestCaptor.getValue().productCategory()).isEqualTo("treatments");
        assertThat(requestCaptor.getValue().limit()).isEqualTo(5);
        assertThat(requestCaptor.getValue().avoidances()).containsExactly("PREGNANT");
        assertThat(requestCaptor.getValue().categories())
                .extracting(CategoryScore::key)
                .containsExactly("acne_score");
        assertThat(requestCaptor.getValue().surveyCategories())
                .extracting(CategoryScore::key)
                .containsExactly("water_score");
        assertThat(requestCaptor.getValue().photoWeight()).isEqualTo(0.7);
        assertThat(result.results()).isEmpty();
        assertThat(result.userId()).isEqualTo(7L);
        then(recommendationHistoryService).should().record(7L, 11L, "v1", List.of());
    }

    @Test
    @DisplayName("저장된 추천 row의 id를 각 상품 결과에 붙여 내려준다 (상세 조회 키)")
    void recommend_attachesPersistedItemIdsToResults() {
        SkinReport skinReport = new SkinReport(
                11L, 7L, "raw-id", "중성", "normal",
                List.of(), List.of(), Instant.parse("2026-07-17T00:00:00Z"), null
        );
        given(skinReportRepository.findById(11L)).willReturn(Optional.of(skinReport));
        given(surveyFeatureResolver.resolve(7L))
                .willReturn(SurveyDerivedInput.of(List.of(), List.of()));
        given(photoQualityPolicyRepository.find()).willReturn(new PhotoQualityPolicy(1.0));
        List<ProductScoreResult> engineResults = List.of(
                scored("product-1", "Serum"),
                scored("product-2", "Toner")
        );
        given(recommendationClient.recommend(any()))
                .willReturn(new ProductRecommendResult(7L, "v1", engineResults));
        given(productCatalogRepository.findSummariesByIds(any())).willReturn(List.of(
                new ProductCatalogSummary("product-1", "n1", "Serum", "P.CALM", null, 0L, BigDecimal.ZERO, null),
                new ProductCatalogSummary("product-2", "n2", "Toner", "P.CALM", null, 0L, BigDecimal.ZERO, null)
        ));
        given(recommendationHistoryService.record(any(), any(), any(), any())).willReturn(List.of(
                persisted(100L, "product-1", 1),
                persisted(101L, "product-2", 2)
        ));

        ProductRecommendResult result = productService.recommend(7L, 11L, 10, "v1", "all");

        assertThat(result.results())
                .extracting(ProductScoreResult::productId, ProductScoreResult::itemId)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("product-1", 100L),
                        org.assertj.core.groups.Tuple.tuple("product-2", 101L)
                );
    }

    @Test
    @DisplayName("all 요청이어도 이력 저장은 한 번만 부른다 — rank가 1..N으로 이어져야 하므로")
    void recommend_all_recordsOnce() {
        SkinReport skinReport = new SkinReport(
                11L, 7L, "raw-id", "중성", "normal",
                List.of(), List.of(), Instant.parse("2026-07-17T00:00:00Z"), null
        );
        given(skinReportRepository.findById(11L)).willReturn(Optional.of(skinReport));
        given(surveyFeatureResolver.resolve(7L))
                .willReturn(SurveyDerivedInput.of(List.of(), List.of()));
        given(photoQualityPolicyRepository.find()).willReturn(new PhotoQualityPolicy(1.0));
        given(recommendationClient.recommend(any()))
                .willReturn(new ProductRecommendResult(7L, "v2", List.of()));

        productService.recommend(7L, 11L, 10, null, "all");

        ArgumentCaptor<RecommendationRequest> requestCaptor =
                ArgumentCaptor.forClass(RecommendationRequest.class);
        then(recommendationClient).should().recommend(requestCaptor.capture());
        assertThat(requestCaptor.getValue().productCategory()).isEqualTo("all");
        assertThat(requestCaptor.getValue().limit()).isEqualTo(10);
        then(recommendationHistoryService).should(org.mockito.Mockito.times(1))
                .record(any(), any(), any(), any());
    }

    @Test
    @DisplayName("결과가 0개면 빈 목록을 그대로 내려준다 (존재하지 않는 id가 나갈 방법이 없다)")
    void recommend_withEmptyResults_returnsEmptyResultsWithoutPhantomId() {
        SkinReport skinReport = new SkinReport(
                11L, 7L, "raw-id", "중성", "normal",
                List.of(), List.of(), Instant.parse("2026-07-17T00:00:00Z"), null
        );
        given(skinReportRepository.findById(11L)).willReturn(Optional.of(skinReport));
        given(surveyFeatureResolver.resolve(7L))
                .willReturn(SurveyDerivedInput.of(List.of(), List.of()));
        given(photoQualityPolicyRepository.find()).willReturn(new PhotoQualityPolicy(1.0));
        given(recommendationClient.recommend(any()))
                .willReturn(new ProductRecommendResult(7L, "v1", List.of()));
        given(recommendationHistoryService.record(7L, 11L, "v1", List.of()))
                .willReturn(List.of());

        ProductRecommendResult result = productService.recommend(
                7L, 11L, 5, "v1", "face masks"
        );

        assertThat(result.results()).isEmpty();
    }

    @Test
    @DisplayName("카탈로그에 없는 상품은 응답에서 걸러낸다 (죽은 상세 링크를 만들지 않는다)")
    void recommend_dropsProductsMissingFromCatalog() {
        SkinReport skinReport = new SkinReport(
                11L, 7L, "raw-id", "중성", "normal",
                List.of(), List.of(), Instant.parse("2026-07-17T00:00:00Z"), null
        );
        given(skinReportRepository.findById(11L)).willReturn(Optional.of(skinReport));
        given(surveyFeatureResolver.resolve(7L))
                .willReturn(SurveyDerivedInput.of(List.of(), List.of()));
        given(photoQualityPolicyRepository.find()).willReturn(new PhotoQualityPolicy(1.0));
        given(recommendationClient.recommend(any())).willReturn(new ProductRecommendResult(
                7L, "v1", List.of(scored("alive", "Serum"), scored("stale", "Toner"))
        ));
        // 카탈로그에는 alive만 남아 있다.
        given(productCatalogRepository.findSummariesByIds(any())).willReturn(List.of(
                new ProductCatalogSummary("alive", "n", "Serum", "P.CALM", null, 0L, BigDecimal.ZERO, null)
        ));
        given(recommendationHistoryService.record(any(), any(), any(), any()))
                .willReturn(List.of(persisted(100L, "alive", 1)));

        ProductRecommendResult result = productService.recommend(7L, 11L, 10, "v1", "all");

        assertThat(result.results())
                .extracting(ProductScoreResult::productId)
                .containsExactly("alive");
    }

    @Test
    @DisplayName("프론트가 선명도를 보낸 리포트는 그 값을 photo_weight로 쓰고, 어드민 기본값은 조회하지 않는다")
    void recommend_usesClientSuppliedSharpness_skipsPolicyLookup() {
        SkinReport skinReport = new SkinReport(
                11L, 7L, "raw-id", "중성", "normal",
                List.of(new CategoryScore("acne_score", "여드름", 0.8)), List.of(),
                Instant.parse("2026-07-17T00:00:00Z"), 0.42
        );
        given(skinReportRepository.findById(11L)).willReturn(Optional.of(skinReport));
        given(surveyFeatureResolver.resolve(7L))
                .willReturn(SurveyDerivedInput.of(List.of(), List.of()));
        given(recommendationClient.recommend(any()))
                .willReturn(new ProductRecommendResult(7L, "v1", List.of()));

        productService.recommend(7L, 11L, 5, "v1", "treatments");

        ArgumentCaptor<RecommendationRequest> requestCaptor =
                ArgumentCaptor.forClass(RecommendationRequest.class);
        then(recommendationClient).should().recommend(requestCaptor.capture());
        assertThat(requestCaptor.getValue().photoWeight()).isEqualTo(0.42);
        then(photoQualityPolicyRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("사진 점수와 설문 점수는 미리 합치지 않고 별도 필드로 그대로 보낸다 " +
            "(둘 중 뭘 우선할지는 recommendation-server의 몫)")
    void recommend_sendsPhotoAndSurveyCategoriesSeparately_doesNotMergeInJava() {
        SkinReport skinReport = new SkinReport(
                11L, 7L, "raw-id", "중성", "normal",
                List.of(new CategoryScore("water_score", "수분", 0.9)), List.of(),
                Instant.parse("2026-07-17T00:00:00Z"), null
        );
        given(skinReportRepository.findById(11L)).willReturn(Optional.of(skinReport));
        given(surveyFeatureResolver.resolve(7L)).willReturn(SurveyDerivedInput.of(
                List.of(),
                // 사진과 같은 키(water_score)라도 여기서는 손대지 않는다 — 합치는 건 Java의 몫이 아니다.
                List.of(new CategoryScore("water_score", "수분", 0.1))
        ));
        given(photoQualityPolicyRepository.find()).willReturn(new PhotoQualityPolicy(1.0));
        given(recommendationClient.recommend(any()))
                .willReturn(new ProductRecommendResult(7L, "v1", List.of()));

        productService.recommend(7L, 11L, 5, "v1", "treatments");

        ArgumentCaptor<RecommendationRequest> requestCaptor =
                ArgumentCaptor.forClass(RecommendationRequest.class);
        then(recommendationClient).should().recommend(requestCaptor.capture());

        assertThat(requestCaptor.getValue().categories())
                .extracting(CategoryScore::key, CategoryScore::score)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("water_score", 0.9));
        assertThat(requestCaptor.getValue().surveyCategories())
                .extracting(CategoryScore::key, CategoryScore::score)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("water_score", 0.1));
    }

    @Test
    @DisplayName("지원하지 않는 카테고리는 추천 서버를 부르기 전에 막는다")
    void recommend_rejectsUnsupportedCategory() {
        SkinReport skinReport = new SkinReport(
                11L, 7L, "raw-id", "중성", "normal",
                List.of(), List.of(), Instant.parse("2026-07-17T00:00:00Z"), null
        );
        given(skinReportRepository.findById(11L)).willReturn(Optional.of(skinReport));

        assertThatThrownBy(() -> productService.recommend(7L, 11L, 5, "v1", "perfumes"))
                .isInstanceOf(ProductException.class)
                .extracting(error -> ((ProductException) error).reason())
                .isEqualTo(ProductException.Reason.INVALID_PRODUCT_QUERY);

        then(recommendationClient).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("상품 상세조회는 카탈로그와 URL이 결합된 결과를 반환한다")
    void getProduct() {
        ProductCatalog product = new ProductCatalog(
                "product-1",
                "calming serum",
                "P.CALM",
                "Serum",
                "https://image/product-1.jpg",
                25L,
                new BigDecimal("0.24000"),
                new BigDecimal("19.99"),
                "상품 상세 설명",
                new ProductUrl("https://shop.example/products/1", "shop.example")
        );
        given(productCatalogRepository.findById(new ProductId("product-1")))
                .willReturn(Optional.of(product));
        given(productReviewJpaRepository.findAllByProductIdOrderByIdAsc("product-1"))
                .willReturn(List.of());
        given(youtuberReviewJpaRepository.findAllByProductIdOrderByIdAsc("product-1"))
                .willReturn(List.of());
        given(productInciAnalysisRepository.findByProductId(new ProductId("product-1")))
                .willReturn(Optional.empty());

        ProductDetailResult result = productService.getProduct("product-1");

        assertThat(result.productName()).isEqualTo("calming serum");
        assertThat(result.mentionCount()).isEqualTo(25L);
        assertThat(result.adRatio()).isEqualByComparingTo("0.24000");
        assertThat(result.content()).isEqualTo("상품 상세 설명");
        assertThat(result.url()).isEqualTo("https://shop.example/products/1");
        assertThat(result.domain()).isEqualTo("shop.example");
    }

    @Test
    @DisplayName("카탈로그에 없는 상품 상세조회는 거부한다")
    void getProduct_notFound() {
        given(productCatalogRepository.findById(new ProductId("missing")))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> productService.getProduct("missing"))
                .isInstanceOf(ProductException.class)
                .extracting(error -> ((ProductException) error).reason())
                .isEqualTo(ProductException.Reason.PRODUCT_NOT_FOUND);
    }

    @Test
    @DisplayName("비회원 설문 추천 — 사진·이력 없이 계산하고 신원 없는 결과를 돌려준다")
    void recommendForGuestSurvey_computesWithoutPersistingAnything() {
        given(rateLimiter.tryConsume(any(), anyInt(), any()))
                .willReturn(new RateLimiter.Decision(true, Duration.ZERO));
        given(surveyFeatureResolver.resolveFromSubmission(any(), any())).willReturn(
                new SurveyDerivedInput(
                        List.of("PREGNANT"),
                        List.of(new CategoryScore("acne_score", "여드름", 0.5)),
                        "dry"
                )
        );
        given(recommendationClient.recommend(any()))
                .willReturn(new ProductRecommendResult(null, "v2.1", List.of()));

        ProductRecommendResult result = productService.recommendForGuestSurvey(
                "127.0.0.1",
                List.of("PREGNANT"),
                List.of(new SubmitSurveyCommand.AnswerInput("ACNE_DIRECT", List.of("ACNE_CLEAR"))),
                5,
                null,
                "treatments"
        );

        ArgumentCaptor<RecommendationRequest> requestCaptor =
                ArgumentCaptor.forClass(RecommendationRequest.class);
        then(recommendationClient).should().recommend(requestCaptor.capture());

        assertThat(requestCaptor.getValue().userId()).isNull();
        assertThat(requestCaptor.getValue().skinReportId()).isNull();
        assertThat(requestCaptor.getValue().skinTypeCode()).isEqualTo("dry");
        assertThat(requestCaptor.getValue().productCategory()).isEqualTo("treatments");
        assertThat(requestCaptor.getValue().categories()).isEmpty();
        assertThat(requestCaptor.getValue().avoidances()).containsExactly("PREGNANT");
        assertThat(requestCaptor.getValue().surveyCategories())
                .extracting(CategoryScore::key)
                .containsExactly("acne_score");
        assertThat(result.userId()).isNull();
        then(skinReportRepository).shouldHaveNoInteractions();
        then(recommendationHistoryService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("비회원 설문 추천 — 한도를 넘기면 계산 전에 막는다")
    void recommendForGuestSurvey_rateLimited_stopsBeforeResolvingSurvey() {
        given(rateLimiter.tryConsume(any(), anyInt(), any()))
                .willReturn(new RateLimiter.Decision(false, Duration.ofHours(3)));

        assertThatThrownBy(() -> productService.recommendForGuestSurvey(
                "1.2.3.4", List.of(), List.of(), 5, null, "treatments"
        )).isInstanceOf(RateLimitExceededException.class);

        then(surveyFeatureResolver).shouldHaveNoInteractions();
        then(recommendationClient).shouldHaveNoInteractions();
    }
}
