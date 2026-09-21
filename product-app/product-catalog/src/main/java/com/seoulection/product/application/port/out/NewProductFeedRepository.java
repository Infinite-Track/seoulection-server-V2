package com.seoulection.product.application.port.out;

import com.seoulection.product.domain.entity.NewProductBatch;

import java.time.Instant;

/** 카탈로그 발행 시각({@code created_at}) 기준 신규 상품 조회. */
public interface NewProductFeedRepository {

    /**
     * {@code since} 보다 뒤에 발행된 상품. 발행 시각을 모르는(null) 상품은 제외한다.
     * 매칭이 없으면 {@link NewProductBatch#empty(Instant)}.
     */
    NewProductBatch findCreatedAfter(Instant since, int limit);
}
