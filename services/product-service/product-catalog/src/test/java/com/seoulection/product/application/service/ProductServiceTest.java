package com.seoulection.product.application.service;

import com.seoulection.product.application.ProductCatalogCursorCodec;
import com.seoulection.product.application.dto.ProductCatalogSliceResult;
import com.seoulection.product.application.dto.ProductDetailResult;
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
import com.seoulection.product.domain.entity.ProductAnalysis;
import com.seoulection.product.domain.entity.ProductEfficacyEffect;
import com.seoulection.product.domain.entity.ProductInciIngredients;
import com.seoulection.product.domain.entity.ProductIngredientAnalysis;
import com.seoulection.product.domain.repository.ProductAnalysisRepository;
import com.seoulection.product.infrastructure.persistence.jpa.ReviewKeywordJpaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {
    @Mock
    ProductCatalogRepository productCatalogRepository;
    @Mock
    ProductCatalogCursorCodec productCatalogCursorCodec;
    @Mock
    ProductReviewJpaRepository productReviewJpaRepository;
    @Mock
    YoutuberReviewJpaRepository youtuberReviewJpaRepository;
    @Mock
    ProductAnalysisRepository productAnalysisRepository;
    @Mock
    ReviewKeywordJpaRepository reviewKeywordJpaRepository;
    @InjectMocks
    ProductService productService;

    @Test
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
    void getProducts_invalidSize() {
        assertThatThrownBy(() -> productService.getProducts(null, null, null, null, null, 51))
                .isInstanceOf(ProductException.class)
                .extracting(error -> ((ProductException) error).reason())
                .isEqualTo(ProductException.Reason.INVALID_PRODUCT_QUERY);

        then(productCatalogRepository).shouldHaveNoInteractions();
    }

    @Test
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
                List.of(new ProductUrl("https://shop.example/products/1", "shop.example", "US"))
        );
        given(productCatalogRepository.findById(new ProductId("product-1")))
                .willReturn(Optional.of(product));
        given(productReviewJpaRepository.findAllByProductIdOrderByIdAsc("product-1"))
                .willReturn(List.of());
        given(youtuberReviewJpaRepository.findAllByProductIdOrderByIdAsc("product-1"))
                .willReturn(List.of());
        given(productAnalysisRepository.findByProductId(new ProductId("product-1")))
                .willReturn(new ProductAnalysis(null, List.of()));
        given(reviewKeywordJpaRepository.findAllByProductIdOrderByMultipleDescKeywordAsc("product-1"))
                .willReturn(List.of());

        ProductDetailResult result = productService.getProduct("product-1");

        // 성분도 효능도 없으면 analysis 는 빈 객체가 아니라 null 이다 — 화면이 분석 영역을 그리지 않는 신호.
        assertThat(result.analysis()).isNull();
        assertThat(result.reviewKeywords()).isEmpty();

        assertThat(result.productName()).isEqualTo("calming serum");
        assertThat(result.mentionCount()).isEqualTo(25L);
        assertThat(result.adRatio()).isEqualByComparingTo("0.24000");
        assertThat(result.content()).isEqualTo("상품 상세 설명");
        assertThat(result.purchaseLinks()).containsExactly(
                new com.seoulection.product.application.dto.PurchaseLinkResult(
                        "https://shop.example/products/1", "shop.example", "US"));
    }

    @Test
    void getProduct_withAnalysis() {
        ProductCatalog product = new ProductCatalog(
                "product-1", "calming serum", "P.CALM", "Serum", null, 25L,
                BigDecimal.ZERO, null, "상품 상세 설명", List.of());
        given(productCatalogRepository.findById(new ProductId("product-1")))
                .willReturn(Optional.of(product));
        given(productReviewJpaRepository.findAllByProductIdOrderByIdAsc("product-1")).willReturn(List.of());
        given(youtuberReviewJpaRepository.findAllByProductIdOrderByIdAsc("product-1")).willReturn(List.of());
        given(reviewKeywordJpaRepository.findAllByProductIdOrderByMultipleDescKeywordAsc("product-1"))
                .willReturn(List.of());
        given(productAnalysisRepository.findByProductId(new ProductId("product-1")))
                .willReturn(new ProductAnalysis(
                        new ProductInciIngredients(
                                List.of("Water", "Niacinamide"),
                                List.of(new ProductIngredientAnalysis(
                                        "Niacinamide", 1, "low", false, List.of(), 0, "low", true, true))),
                        // 효능 이름은 DB 의 content 를 사람이 읽는 형태로 바꾼 값이다("skin_barrier" → "Barrier Repair").
                        List.of(new ProductEfficacyEffect(
                                "Barrier Repair", 1, List.of("Niacinamide"), "moderate", "clinical"))));

        var analysis = productService.getProduct("product-1").analysis();

        assertThat(analysis.declaredIngredients()).containsExactly("Water", "Niacinamide");
        assertThat(analysis.analyzedIngredients()).singleElement()
                .satisfies(ingredient -> assertThat(ingredient.inciName()).isEqualTo("Niacinamide"));
        assertThat(analysis.effects()).singleElement().satisfies(effect -> {
            assertThat(effect.target()).isEqualTo("Barrier Repair");
            // ★ 설명 사전의 키는 snake_case 다 — 표시용 이름("Barrier Repair")으로도 찾아져야 한다(V1 #59).
            assertThat(effect.description()).isNotNull();
            assertThat(effect.contributingIngredients()).containsExactly("Niacinamide");
        });
    }

    @Test
    void getProduct_notFound() {
        given(productCatalogRepository.findById(new ProductId("missing")))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> productService.getProduct("missing"))
                .isInstanceOf(ProductException.class)
                .extracting(error -> ((ProductException) error).reason())
                .isEqualTo(ProductException.Reason.PRODUCT_NOT_FOUND);
    }
}
