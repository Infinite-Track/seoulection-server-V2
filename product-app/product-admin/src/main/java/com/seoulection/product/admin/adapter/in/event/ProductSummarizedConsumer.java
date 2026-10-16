package com.seoulection.product.admin.adapter.in.event;

import com.seoulection.contract.pipeline.ProductSummarizedV1;
import com.seoulection.product.admin.application.service.ProductSummaryProjectionService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class ProductSummarizedConsumer {

    private final ObjectMapper objectMapper;
    private final ProductSummaryProjectionService projection;

    @KafkaListener(topics = ProductSummarizedV1.TOPIC)
    public void consume(String payload) {
        ProductSummarizedV1 event = objectMapper.readValue(payload, ProductSummarizedV1.class);
        if (!ProductSummarizedV1.EVENT_TYPE.equals(event.eventType())
                || event.schemaVersion() != ProductSummarizedV1.SCHEMA_VERSION) {
            throw new IllegalArgumentException("Unsupported product summarized contract");
        }
        projection.project(event);
    }
}
