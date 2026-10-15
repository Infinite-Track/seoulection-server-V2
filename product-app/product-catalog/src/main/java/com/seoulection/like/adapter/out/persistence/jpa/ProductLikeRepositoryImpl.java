package com.seoulection.like.adapter.out.persistence.jpa;

import com.seoulection.like.domain.entity.ProductLike;
import com.seoulection.like.application.port.out.ProductLikeRepository;
import com.seoulection.like.domain.vo.ProductLikeCursor;
import com.seoulection.like.domain.vo.UserId;
import com.seoulection.product.domain.vo.ProductId;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.util.List;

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

    @Override
    public int deleteAllByUser(UserId userId) {
        return jpaRepository.deleteAllByUserId(userId.value());
    }

    @Override
    public List<ProductLike> findHistory(
            UserId userId,
            ProductLikeCursor cursor,
            int limit
    ) {
        List<ProductLikeJpaEntity> entities = cursor == null
                ? jpaRepository.findByUserIdOrderByCreatedAtDescProductIdDesc(
                        userId.value(),
                        PageRequest.of(0, limit)
                )
                : jpaRepository.findHistoryAfter(
                        userId.value(),
                        cursor.likedAt(),
                        cursor.productId(),
                        PageRequest.of(0, limit)
                );

        return entities.stream()
                .map(ProductLikeJpaEntity::toDomain)
                .toList();
    }
}
