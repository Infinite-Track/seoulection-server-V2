package com.seoulection.productevent.application.port.out;

import com.seoulection.productevent.domain.ProductEvent;

/** 행동 기록의 나가는 문. 구현은 adapter/out 이 가진다. */
public interface ProductEventRepository {
    void save(ProductEvent event);
}
