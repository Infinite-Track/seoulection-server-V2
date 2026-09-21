package com.seoulection.product.application.service;

import com.seoulection.product.application.dto.NewProductFeedResult;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.application.port.out.NewProductFeedRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * 서비스 간 내부 API — "이 시각 이후 카탈로그에 발행된 상품". 소비자는 알림 서비스다.
 *
 * <p>"새 상품"의 정의는 파이프라인이 채우는 {@code products_catalog.created_at}(카탈로그 최초 발행 시각)이다.
 * 이 서비스는 그 값을 <b>읽기만</b> 한다 — 값의 의미와 재생성 시 유지는 파이프라인과의 계약(notification-feeds.md).
 */
@Service
@RequiredArgsConstructor
public class NewProductFeedService {

    static final int DEFAULT_LIMIT = 20;
    static final int MAX_LIMIT = 100;

    private final NewProductFeedRepository newProductFeedRepository;

    @Transactional(readOnly = true)
    public NewProductFeedResult createdAfter(Instant since, Integer requestedLimit) {
        if (since == null) {
            throw new ProductException(ProductException.Reason.INVALID_PRODUCT_QUERY, "신규 상품 피드 since 누락");
        }
        int limit = requestedLimit == null ? DEFAULT_LIMIT : requestedLimit;
        // 범위 밖을 잘라 맞추지 않고 거절한다 — ProductService.getProducts 의 size 와 같은 방침.
        // 소비자가 잘못된 값을 보냈다는 걸 조용히 덮으면 "왜 20개만 오지"를 소비자 쪽에서 추적하게 된다.
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new ProductException(ProductException.Reason.INVALID_PRODUCT_QUERY,
                    "신규 상품 피드 limit 범위 초과 limit=" + limit);
        }
        return NewProductFeedResult.from(newProductFeedRepository.findCreatedAfter(since, limit));
    }
}
