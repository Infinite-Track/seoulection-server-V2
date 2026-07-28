package com.seoulection.product.application.service;

import com.seoulection.product.application.client.RecommendationClient;
import com.seoulection.product.application.ProductCatalogCursorCodec;
import com.seoulection.product.application.dto.ProductCatalogSliceResult;
import com.seoulection.product.application.dto.ProductDetailResult;
import com.seoulection.product.application.dto.ProductRecommendResult;
import com.seoulection.product.application.dto.ProductRecommendationBatchResult;
import com.seoulection.product.application.dto.RecommendationRequest;
import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import com.seoulection.product.domain.vo.ProductCatalogCursor;
import com.seoulection.product.domain.vo.ProductId;
import com.seoulection.product.domain.vo.ProductCatalogSearchCondition;
import com.seoulection.product.domain.vo.ProductUrl;
import com.seoulection.recommendation.application.RecommendationHistoryService;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.repository.SkinReportRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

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

    @InjectMocks
    ProductService productService;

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
                new BigDecimal("0.24000")
        );
        ProductCatalogSummary second = new ProductCatalogSummary(
                "product-2", "calming ampoule", "Serum", "P.CALM",
                null, 10L, new BigDecimal("0.10000")
        );
        ProductCatalogSummary extra = new ProductCatalogSummary(
                "product-3", "calming toner", "Serum", "P.CALM",
                null, 5L, BigDecimal.ZERO
        );
        ProductCatalogCursor cursor = new ProductCatalogCursor("product-0");
        given(productCatalogCursorCodec.decode("cursor-value")).willReturn(cursor);
        given(productCatalogRepository.search(
                new ProductCatalogSearchCondition("calming", "P.CALM", "Serum"),
                cursor,
                3
        )).willReturn(List.of(first, second, extra));
        given(productCatalogCursorCodec.encode(new ProductCatalogCursor("product-2")))
                .willReturn("next-value");

        ProductCatalogSliceResult result = productService.getProducts(
                "  calming  ",
                "  P.CALM  ",
                "  Serum  ",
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
        assertThatThrownBy(() -> productService.getProducts(null, null, null, null, 51))
                .isInstanceOf(ProductException.class)
                .extracting(error -> ((ProductException) error).reason())
                .isEqualTo(ProductException.Reason.INVALID_PRODUCT_QUERY);

        then(productCatalogRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("API 서버가 만든 배치 ID를 추천 요청과 사용자 이력에 동일하게 사용한다")
    void recommend_recordsHistory() {
        SkinReport skinReport = new SkinReport(
                11L, 7L, "raw-id", "중성", "normal",
                List.of(), List.of(), Instant.parse("2026-07-17T00:00:00Z")
        );
        given(skinReportRepository.findById(11L)).willReturn(Optional.of(skinReport));
        given(recommendationClient.recommend(any())).willAnswer(invocation -> {
            RecommendationRequest request = invocation.getArgument(0);
            return new ProductRecommendResult(
                    7L,
                    "v1",
                    request.batches().stream()
                            .map(batch -> new ProductRecommendationBatchResult(
                                    batch.category(),
                                    batch.batchId(),
                                    List.of()
                            ))
                            .toList()
            );
        });

        ProductRecommendResult result = productService.recommend(
                7L, 11L, 5, "v1", "treatments"
        );

        ArgumentCaptor<RecommendationRequest> requestCaptor =
                ArgumentCaptor.forClass(RecommendationRequest.class);
        then(recommendationClient).should().recommend(requestCaptor.capture());
        UUID batchId = requestCaptor.getValue().batches().get(0).batchId();

        assertThat(batchId).isNotNull();
        assertThat(requestCaptor.getValue().algorithm()).isEqualTo("v1");
        assertThat(requestCaptor.getValue().batches())
                .extracting(batch -> batch.category())
                .containsExactly("treatments");
        assertThat(result.batches()).hasSize(1);
        assertThat(result.batches().get(0).batchId()).isEqualTo(batchId);
        assertThat(result.userId()).isEqualTo(7L);
        then(recommendationHistoryService).should().record(
                batchId,
                7L,
                11L,
                "v1",
                List.of()
        );
    }

    @Test
    @DisplayName("최초 all 요청은 여섯 카테고리마다 서로 다른 배치 ID를 만든다")
    void recommend_allCreatesBatchPerCategory() {
        SkinReport skinReport = new SkinReport(
                11L, 7L, "raw-id", "중성", "normal",
                List.of(), List.of(), Instant.parse("2026-07-17T00:00:00Z")
        );
        given(skinReportRepository.findById(11L)).willReturn(Optional.of(skinReport));
        given(recommendationClient.recommend(any())).willAnswer(invocation -> {
            RecommendationRequest request = invocation.getArgument(0);
            return new ProductRecommendResult(
                    7L,
                    "v2",
                    request.batches().stream()
                            .map(batch -> new ProductRecommendationBatchResult(
                                    batch.category(),
                                    batch.batchId(),
                                    List.of()
                            ))
                            .toList()
            );
        });

        ProductRecommendResult result = productService.recommend(
                7L, 11L, 5, null, "all"
        );

        ArgumentCaptor<RecommendationRequest> requestCaptor =
                ArgumentCaptor.forClass(RecommendationRequest.class);
        then(recommendationClient).should().recommend(requestCaptor.capture());

        assertThat(requestCaptor.getValue().batches())
                .extracting(batch -> batch.category())
                .containsExactly(
                        "treatments",
                        "cleansers",
                        "toners",
                        "moisturizers",
                        "sunscreens",
                        "face masks"
                );
        assertThat(requestCaptor.getValue().batches())
                .extracting(batch -> batch.batchId())
                .doesNotHaveDuplicates();
        assertThat(result.batches()).hasSize(6);
        then(recommendationHistoryService).should(
                org.mockito.Mockito.times(6)
        ).record(any(), any(), any(), any(), any());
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
                "상품 상세 설명",
                new ProductUrl("https://shop.example/products/1", "shop.example")
        );
        given(productCatalogRepository.findById(new ProductId("product-1")))
                .willReturn(Optional.of(product));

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
}
