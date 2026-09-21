package com.seoulection.product.adapter.out.persistence.jpa;

import com.seoulection.product.application.dto.ProductReviewResult;
import com.seoulection.product.application.dto.ReviewKeywordResult;
import com.seoulection.product.application.dto.YoutuberReviewResult;
import com.seoulection.product.application.port.out.ProductReviewRepository;
import com.seoulection.product.domain.vo.ProductId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class ProductReviewRepositoryImpl implements ProductReviewRepository {

    private final ProductReviewJpaRepository productReviewJpaRepository;
    private final YoutuberReviewJpaRepository youtuberReviewJpaRepository;
    private final ReviewKeywordJpaRepository reviewKeywordJpaRepository;

    @Override
    public List<ProductReviewResult> findProductReviews(ProductId productId) {
        return productReviewJpaRepository.findAllByProductIdOrderByIdAsc(productId.value())
                .stream().map(ProductReviewJpaEntity::toResult).toList();
    }

    @Override
    public List<YoutuberReviewResult> findYoutuberReviews(ProductId productId) {
        return youtuberReviewJpaRepository.findAllByProductIdOrderByIdAsc(productId.value())
                .stream().map(YoutuberReviewJpaEntity::toResult).toList();
    }

    @Override
    public List<ReviewKeywordResult> findReviewKeywords(ProductId productId) {
        return reviewKeywordJpaRepository.findAllByProductIdOrderByMultipleDescKeywordAsc(productId.value())
                .stream().map(ReviewKeywordJpaEntity::toResult).toList();
    }
}
