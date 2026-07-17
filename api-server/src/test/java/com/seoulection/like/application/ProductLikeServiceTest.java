package com.seoulection.like.application;

import com.seoulection.like.application.dto.ProductLikeStatusResult;
import com.seoulection.like.domain.entity.ProductLike;
import com.seoulection.like.domain.repository.ProductLikeRepository;
import com.seoulection.like.domain.vo.UserId;
import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import com.seoulection.product.domain.vo.ProductId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
}
