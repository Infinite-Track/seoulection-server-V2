package com.seoulection.product.application.port.out;

import java.util.Collection;
import java.util.Set;

/**
 * "이 사용자가 최신 피부 리포트에서 처음 추천받은 상품"을 아는 쪽에 묻는 포트.
 *
 * <p>추천 이력의 주인은 recommendation-app 이다(별도 DB). product 는 그 테이블을 읽지 않고 물어본다 —
 * V1 은 한 DB 라 같은 트랜잭션에서 조인했지만 V2 에서는 서비스 경계를 넘는다.
 */
public interface FirstPickProductReader {

    /**
     * @param userId     null 이면 비회원이다 — 묻지 않고 빈 집합을 돌려준다.
     * @param productIds 화면에 실린 상품들. 이 중에서만 고른다.
     * @return 첫 추천에 들어 있던 상품 ID. <b>확인하지 못하면 빈 집합</b>이다(홈은 추천 표시 없이도 떠야 한다).
     */
    Set<String> findFirstPickProductIds(Long userId, Collection<String> productIds);
}
