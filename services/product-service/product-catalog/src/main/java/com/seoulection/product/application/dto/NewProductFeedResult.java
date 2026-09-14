package com.seoulection.product.application.dto;

import com.seoulection.product.domain.entity.NewProduct;
import com.seoulection.product.domain.entity.NewProductBatch;

import java.time.Instant;
import java.util.List;

/** 신규 상품 피드 한 번의 결과. 필드 의미는 {@link NewProductBatch} 참조. */
public record NewProductFeedResult(
        long totalCount,
        Instant until,
        List<Item> items
) {
    public record Item(
            String productId,
            String asin,
            String name,
            String brand,
            Instant createdAt
    ) {
        static Item from(NewProduct product) {
            return new Item(product.productId(), product.asin(), product.name(), product.brand(),
                    product.createdAt());
        }
    }

    public static NewProductFeedResult from(NewProductBatch batch) {
        return new NewProductFeedResult(
                batch.totalCount(),
                batch.until(),
                batch.items().stream().map(Item::from).toList());
    }
}
