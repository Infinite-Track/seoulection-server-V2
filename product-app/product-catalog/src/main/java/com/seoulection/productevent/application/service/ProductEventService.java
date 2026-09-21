package com.seoulection.productevent.application.service;

import com.seoulection.productevent.application.port.out.ProductEventRepository;
import com.seoulection.productevent.domain.ProductEvent;
import com.seoulection.productevent.domain.ProductEventSource;
import com.seoulection.productevent.domain.ProductEventType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class ProductEventService {

    private final ProductEventRepository productEventRepository;

    @Transactional
    public void record(
            Long userId,
            String productId,
            Long recommendationItemId,
            ProductEventType eventType,
            ProductEventSource source
    ) {
        productEventRepository.save(new ProductEvent(
                userId,
                productId,
                recommendationItemId,
                eventType,
                source,
                Instant.now()
        ));
    }
}
