package com.seoulection.product.admin.adapter.in.event;

import com.seoulection.contract.pipeline.ProductSummarizedV1;
import com.seoulection.product.admin.application.service.ProductSummaryProjectionService;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProductSummarizedConsumerTest {

    @Test
    void validatesAndProjectsContractEvent() {
        ObjectMapper mapper = mock(ObjectMapper.class);
        ProductSummaryProjectionService projection = mock(ProductSummaryProjectionService.class);
        var consumer = new ProductSummarizedConsumer(mapper, projection);
        var event = new ProductSummarizedV1(
                "evt-1", ProductSummarizedV1.EVENT_TYPE, ProductSummarizedV1.SCHEMA_VERSION,
                Instant.parse("2026-10-16T00:00:00Z"), "B0TEST", "mongo-id",
                Instant.parse("2026-10-16T00:00:00Z"), "run-1",
                List.of(ProductSummarizedV1.ProductSummarizedV1CollectionsItem.products_summarized,
                        ProductSummarizedV1.ProductSummarizedV1CollectionsItem.products_normalized));
        when(mapper.readValue("payload", ProductSummarizedV1.class)).thenReturn(event);

        consumer.consume("payload");

        verify(projection).project(event);
    }
}
