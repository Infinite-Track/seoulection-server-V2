package com.seoulection.like.application;

import com.seoulection.like.application.dto.ProductLikeStatusResult;
import com.seoulection.like.domain.entity.ProductLike;
import com.seoulection.like.domain.repository.ProductLikeRepository;
import com.seoulection.like.domain.vo.UserId;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import com.seoulection.product.domain.vo.ProductId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProductLikeService {

    private final ProductLikeRepository productLikeRepository;
    private final ProductCatalogRepository productCatalogRepository;

    /** 같은 좋아요 요청이 반복되어도 하나만 저장한다. */
    @Transactional
    public void add(Long rawUserId, String rawProductId) {
        UserId userId = new UserId(rawUserId);
        ProductId productId = new ProductId(rawProductId);

        productCatalogRepository.findById(productId)
                .orElseThrow(() -> new ProductException(
                        ProductException.Reason.PRODUCT_NOT_FOUND,
                        "좋아요 대상 상품 없음 productId=" + productId.value()
                ));

        productLikeRepository.addIfAbsent(
                ProductLike.create(userId, productId)
        );
    }

    /** 같은 삭제 요청이 반복되어도 성공으로 처리한다. */
    @Transactional
    public void remove(Long rawUserId, String rawProductId) {
        UserId userId = new UserId(rawUserId);
        ProductId productId = new ProductId(rawProductId);

        productLikeRepository.delete(userId, productId);
    }

    public ProductLikeStatusResult getStatus(Long rawUserId, String rawProductId) {
        UserId userId = new UserId(rawUserId);
        ProductId productId = new ProductId(rawProductId);

        return new ProductLikeStatusResult(
                productId.value(),
                productLikeRepository.exists(userId, productId)
        );
    }
}
