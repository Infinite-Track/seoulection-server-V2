package com.seoulection.like.application.dto;

import com.seoulection.productevent.domain.ProductEventSource;

/**
 * 좋아요/해제 한 번에 딸려 오는 맥락 — 어느 추천 항목에서, 어느 화면에서 눌렀는지.
 *
 * <p>웹의 요청 본문(ProductLikeActionRequest)과 따로 두는 이유: 서비스가 web 어댑터의 타입을 알면
 * 의존 방향이 거꾸로 선다. 본문 없는 옛 요청도 있어 {@link #DEFAULT} 로 받는다.
 */
public record ProductLikeAction(Long recommendationItemId, ProductEventSource source) {

    /** 본문이 없는 요청 — 상품 상세에서 누른 것으로 본다. */
    public static final ProductLikeAction DEFAULT =
            new ProductLikeAction(null, ProductEventSource.PRODUCT_DETAIL);

    public ProductLikeAction {
        source = source == null ? ProductEventSource.PRODUCT_DETAIL : source;
    }
}
