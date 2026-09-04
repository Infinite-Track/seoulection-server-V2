package com.seoulection.notification.application.port;

import java.time.Instant;
import java.util.List;

/**
 * "언제 이후에 새로 들어온 상품이 있나"를 <b>상품 서비스에 물어보는</b> 포트.
 *
 * <p>🔴 <b>상품 테이블을 직접 조회하지 않는다</b>(FR-023a). 상품의 주인은 상품 서비스이고,
 * 알림 서비스가 그 저장소를 들여다보면 스키마 변경이 조용히 이쪽을 깨뜨린다.
 *
 * <p><b>왜 폴링인가:</b> 상품은 데이터 파이프라인이 넣는다 — 앱을 거치지 않으므로 애플리케이션 안에
 * "저장됨" 사건을 발행할 지점이 없다. 메시지 브로커도 아직 없다. 주기 폴링이 지금 구조에서 가장 단순하고,
 * 상품 적재가 배치라 실시간성도 필요 없다.
 */
public interface NewProductFeed {

    /**
     * {@code since} <b>이후</b>에 만들어진 상품을 최신순으로 돌려준다.
     *
     * <p>⚠️ 상품 서비스가 응답하지 않으면 예외를 던진다. 알림 서비스는 <b>체크포인트를 전진시키지 않고</b>
     * 다음 주기에 다시 시도한다 — 빈 목록으로 뭉개면 그 구간의 상품이 영원히 안 알려진다.
     */
    List<NewProduct> createdAfter(Instant since, int limit);

    /** 알림 문구에 필요한 최소한만 받는다. 상품 전체를 끌고 오지 않는다. */
    record NewProduct(Long productId, String name, String brand, Instant createdAt) {
    }
}
