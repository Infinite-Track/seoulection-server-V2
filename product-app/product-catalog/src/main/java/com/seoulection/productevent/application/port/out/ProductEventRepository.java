package com.seoulection.productevent.application.port.out;

import com.seoulection.productevent.domain.ProductEvent;

/** 행동 기록의 나가는 문. 구현은 adapter/out 이 가진다. */
public interface ProductEventRepository {
    void save(ProductEvent event);

    /**
     * 회원 탈퇴 — 그 사용자의 행동 기록에서 user_id 만 끊는다(V13). 개인과의 연결은 사라지고 집계는 남는다.
     * 몇 번 불러도 결과가 같다(멱등). @return 끊은 건수
     */
    int detachUser(Long userId);
}
