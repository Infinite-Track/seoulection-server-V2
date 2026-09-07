package com.seoulection.productevent.application;

import com.seoulection.productevent.domain.ProductEventSource;
import com.seoulection.productevent.domain.ProductEventType;
import com.seoulection.productevent.infrastructure.ProductEventJpaEntity;
import com.seoulection.productevent.infrastructure.ProductEventJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class ProductEventService {

    private final ProductEventJpaRepository repository;

    @Transactional
    public void record(
            Long userId,
            String productId,
            Long recommendationItemId,
            ProductEventType eventType,
            ProductEventSource source
    ) {
        repository.save(new ProductEventJpaEntity(
                userId,
                productId,
                recommendationItemId,
                eventType,
                source,
                Instant.now()
        ));
    }
}
