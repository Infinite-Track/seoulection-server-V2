package com.seoulection.productevent.adapter.out.persistence.jpa;

import com.seoulection.productevent.application.port.out.ProductEventRepository;
import com.seoulection.productevent.domain.ProductEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ProductEventRepositoryImpl implements ProductEventRepository {

    private final ProductEventJpaRepository jpaRepository;

    @Override
    public void save(ProductEvent event) {
        jpaRepository.save(new ProductEventJpaEntity(
                event.userId(),
                event.productId(),
                event.recommendationItemId(),
                event.eventType(),
                event.source(),
                event.occurredAt()
        ));
    }

    @Override
    public int detachUser(Long userId) {
        return jpaRepository.detachUser(userId);
    }
}
