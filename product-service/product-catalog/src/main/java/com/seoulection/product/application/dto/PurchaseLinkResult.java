package com.seoulection.product.application.dto;

import com.seoulection.product.domain.vo.ProductUrl;

/** 상품에 연결된 판매처 URL. region은 현재 US를 기본값으로 저장한다. */
public record PurchaseLinkResult(String url, String domain, String region) {
    public static PurchaseLinkResult from(ProductUrl link) {
        return new PurchaseLinkResult(link.url(), link.domain(), link.region());
    }
}
