package com.seoulection.like.application.service;

import com.seoulection.like.application.dto.ProductLikeHistorySliceResult;
import com.seoulection.like.application.dto.ProductLikeStatusResult;
import com.seoulection.like.domain.entity.ProductLike;
import com.seoulection.like.application.port.out.ProductLikeRepository;
import com.seoulection.like.domain.vo.UserId;
import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.application.port.out.ProductCatalogRepository;
import com.seoulection.product.domain.vo.ProductId;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
class ProductLikeServiceTest {

    private static final String PRODUCT_ID = "6a4a584cd24e9523af8cda63";

    @Mock
    ProductLikeRepository productLikeRepository;

    @Mock
    ProductCatalogRepository productCatalogRepository;

    @Mock
    ProductLikeCursorCodec cursorCodec;

    @InjectMocks
    ProductLikeService service;

    @Test
    @DisplayName("존재하는 상품에 좋아요를 등록한다")
    void add_existingProduct() {
        given(productCatalogRepository.findById(any()))
                .willReturn(Optional.of(mock(ProductCatalog.class)));

        service.add(1L, PRODUCT_ID);

        ArgumentCaptor<ProductLike> captor = ArgumentCaptor.forClass(ProductLike.class);
        then(productLikeRepository).should().addIfAbsent(captor.capture());
        assertThat(captor.getValue().userId().value()).isEqualTo(1L);
        assertThat(captor.getValue().productId().value()).isEqualTo(PRODUCT_ID);
    }

    @Test
    @DisplayName("존재하지 않는 상품에는 좋아요를 등록하지 않는다")
    void add_missingProduct_isRejected() {
        given(productCatalogRepository.findById(any())).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.add(1L, PRODUCT_ID))
                .isInstanceOf(ProductException.class)
                .extracting(e -> ((ProductException) e).reason())
                .isEqualTo(ProductException.Reason.PRODUCT_NOT_FOUND);

        then(productLikeRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("사용자의 상품 좋아요 여부를 조회한다")
    void getStatus() {
        UserId userId = new UserId(1L);
        ProductId productId = new ProductId(PRODUCT_ID);
        given(productLikeRepository.exists(userId, productId)).willReturn(true);

        ProductLikeStatusResult result = service.getStatus(1L, PRODUCT_ID);

        assertThat(result.productId()).isEqualTo(PRODUCT_ID);
        assertThat(result.liked()).isTrue();
    }

    @Test
    @DisplayName("사용자의 상품 좋아요를 멱등 삭제한다")
    void remove() {
        UserId userId = new UserId(1L);
        ProductId productId = new ProductId(PRODUCT_ID);

        service.remove(1L, PRODUCT_ID);

        then(productLikeRepository).should().delete(userId, productId);
        then(productCatalogRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("좋아요 이력은 최신순을 유지하며 상품 카탈로그와 조합한다")
    void getHistory() {
        String secondProductId = "3fe5df13f8d689ad3d91cd90";
        String thirdProductId = "9348ea921e7e265639c35fab";
        Instant firstLikedAt = Instant.parse("2026-07-19T10:00:00Z");
        Instant secondLikedAt = Instant.parse("2026-07-19T09:00:00Z");
        UserId userId = new UserId(1L);
        List<ProductLike> fetched = List.of(
                new ProductLike(userId, new ProductId(PRODUCT_ID), firstLikedAt),
                new ProductLike(userId, new ProductId(secondProductId), secondLikedAt),
                new ProductLike(
                        userId,
                        new ProductId(thirdProductId),
                        Instant.parse("2026-07-19T08:00:00Z")
                )
        );
        given(productLikeRepository.findHistory(userId, null, 3)).willReturn(fetched);
        given(productCatalogRepository.findSummariesByIds(any())).willReturn(List.of(
                summary(secondProductId, "두 번째 제품"),
                summary(PRODUCT_ID, "첫 번째 제품")
        ));
        given(cursorCodec.encode(any())).willReturn("next-cursor");

        ProductLikeHistorySliceResult result = service.getHistory(1L, null, 2);

        assertThat(result.items())
                .extracting(item -> item.productId())
                .containsExactly(PRODUCT_ID, secondProductId);
        assertThat(result.items().get(0).productName()).isEqualTo("첫 번째 제품");
        assertThat(result.items().get(0).likedAt()).isEqualTo(firstLikedAt);
        assertThat(result.nextCursor()).isEqualTo("next-cursor");
        assertThat(result.hasNext()).isTrue();
    }

    @Test
    @DisplayName("좋아요 이력 조회 크기는 1부터 50까지만 허용한다")
    void getHistory_rejectsInvalidSize() {
        assertThatThrownBy(() -> service.getHistory(1L, null, 51))
                .isInstanceOf(com.seoulection.like.domain.exception.ProductLikeException.class)
                .extracting(e -> ((com.seoulection.like.domain.exception.ProductLikeException) e).reason())
                .isEqualTo(com.seoulection.like.domain.exception.ProductLikeException.Reason.INVALID_PAGE_SIZE);

        then(productLikeRepository).shouldHaveNoInteractions();
        then(productCatalogRepository).shouldHaveNoInteractions();
        then(cursorCodec).shouldHaveNoInteractions();
    }

    private ProductCatalogSummary summary(String productId, String name) {
        return new ProductCatalogSummary(
                productId,
                name,
                "serum",
                "서울렉션",
                null,
                0L,
                BigDecimal.ZERO,
                new BigDecimal("19.99")
        );
    }
}
