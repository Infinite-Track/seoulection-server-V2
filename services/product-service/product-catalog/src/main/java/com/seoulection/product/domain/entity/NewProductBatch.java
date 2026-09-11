package com.seoulection.product.domain.entity;

import java.time.Instant;
import java.util.List;

/**
 * 어떤 시각 이후에 발행된 상품들 — 앞쪽 일부({@code items})와 <b>전체의 요약</b>({@code totalCount}·{@code until}).
 *
 * <p>🔴 요약이 items 와 따로 있는 이유: 파이프라인은 한 번의 실행으로 여러 상품을 <b>같은 시각</b>으로 발행할 수 있다.
 * 소비자가 "items 만 받고 그 최대 시각으로 전진"하면 limit 을 넘친 나머지가 전진한 시각과 같거나 작아
 * 다음 조회({@code > since})에서 <b>영영 빠진다.</b> 그래서 전진할 시각은 매칭 전체의 최대값인
 * {@code until} 로 주고, 알릴 개수는 {@code totalCount} 로 준다.
 *
 * @param totalCount 조건에 맞는 전체 개수(items 수가 아니다)
 * @param until      매칭 전체의 최대 {@code createdAt}. 매칭이 없으면 요청한 since 그대로
 * @param items      {@code createdAt} 오름차순, 같으면 productId 오름차순의 앞쪽 limit 개
 */
public record NewProductBatch(
        long totalCount,
        Instant until,
        List<NewProduct> items
) {
    public NewProductBatch {
        items = List.copyOf(items);
    }

    public static NewProductBatch empty(Instant since) {
        return new NewProductBatch(0, since, List.of());
    }
}
