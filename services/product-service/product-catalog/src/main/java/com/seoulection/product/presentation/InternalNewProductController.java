package com.seoulection.product.presentation;

import com.seoulection.product.application.service.NewProductFeedService;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.presentation.dto.response.NewProductFeedResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.format.DateTimeParseException;

/**
 * 서비스 간 내부 API. 소비자는 notification-service 하나다.
 *
 * <p>🔴 게이트웨이에 라우팅하지 않는다 — 외부에서 닿을 경로가 아니다. 인증 없이 열려 있는 것은
 * compose 네트워크 안에서만 닿는다는 전제다(SecurityConfig 에 이 경로만 명시적으로 permitAll).
 */
@RestController
@RequiredArgsConstructor
public class InternalNewProductController {

    private final NewProductFeedService newProductFeedService;

    /**
     * @param since ISO-8601 시각({@code 2026-09-11T07:00:00Z}). 이 시각 <b>이후</b>(초과) 카탈로그에 발행된 상품만.
     * @param limit items 최대 개수. 기본 20, 1~100. totalCount·until 은 limit 과 무관하게 전체 기준이다.
     */
    @GetMapping("/internal/v1/products/created-after")
    public NewProductFeedResponse createdAfter(
            // required=false 로 받고 직접 거절한다. 필수로 두면 누락이 MissingServletRequestParameterException 이
            // 되는데 이 서비스엔 그 핸들러가 없어 catch-all 이 500 으로 삼킨다(likely-mistakes #32).
            @RequestParam(required = false) String since,
            @RequestParam(required = false) Integer limit
    ) {
        return NewProductFeedResponse.from(newProductFeedService.createdAfter(parseSince(since), limit));
    }

    private Instant parseSince(String since) {
        if (since == null || since.isBlank()) {
            throw new ProductException(ProductException.Reason.INVALID_PRODUCT_QUERY, "신규 상품 피드 since 누락");
        }
        try {
            return Instant.parse(since);
        } catch (DateTimeParseException e) {
            throw new ProductException(ProductException.Reason.INVALID_PRODUCT_QUERY,
                    "신규 상품 피드 since 형식 오류 since=" + since, e);
        }
    }
}
