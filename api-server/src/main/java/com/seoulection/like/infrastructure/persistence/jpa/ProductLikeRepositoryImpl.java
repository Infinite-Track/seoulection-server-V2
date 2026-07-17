package com.seoulection.like.infrastructure.persistence.jpa;

import com.seoulection.like.domain.entity.ProductLike;
import com.seoulection.like.domain.repository.ProductLikeRepository;
import com.seoulection.like.domain.vo.UserId;
import com.seoulection.product.domain.vo.ProductId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ProductLikeRepositoryImpl implements ProductLikeRepository {

    private final ProductLikeJpaRepository jpaRepository;

    @Override
    public boolean addIfAbsent(ProductLike productLike) {
        return jpaRepository.insertIfAbsent(
                productLike.userId().value(),
                productLike.productId().value(),
                productLike.createdAt()
        ) == 1;
    }

    @Override
    public boolean exists(UserId userId, ProductId productId) {
        return jpaRepository.existsByUserIdAndProductId(
                userId.value(),
                productId.value()
        );
    }

    @Override
    public boolean delete(UserId userId, ProductId productId) {
        return jpaRepository.deleteByUserIdAndProductId(
                userId.value(),
                productId.value()
        ) == 1;
    }
}
