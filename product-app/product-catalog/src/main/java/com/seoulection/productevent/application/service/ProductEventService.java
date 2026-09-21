package com.seoulection.productevent.application.service;

import com.seoulection.productevent.domain.ProductEventSource;
import com.seoulection.productevent.domain.ProductEventType;
import com.seoulection.productevent.adapter.out.persistence.jpa.ProductEventJpaEntity;
import com.seoulection.productevent.adapter.out.persistence.jpa.ProductEventJpaRepository;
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
