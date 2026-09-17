package com.seoulection.notification.application.port.out;

import java.time.Instant;
import java.util.List;

/**
 * "언제 이후에 새로 들어온 상품이 있나"를 <b>상품 서비스에 물어보는</b> 포트.
 * 계약 원문: {@code specs/006-gateway-msa-split/contracts/notification-feeds.md} "product → notification".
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
     * {@code since} <b>초과</b>의 {@code createdAt} 을 가진 상품(시각은 상품 서비스 쪽 값이다).
     *
     * <p>🔴 다음 호출의 {@code since} 는 반드시 {@link NewProductBatch#until()} 이다. {@code items} 의 최대 시각으로
     * 전진하면 {@code limit} 초과분을 영영 건너뛴다(파이프라인이 한 번에 적재한 상품은 같은 시각을 가질 수 있다).
     *
     * <p>⚠️ 상품 서비스가 응답하지 않거나 계약에 어긋난 응답을 주면 예외를 던진다. 알림 서비스는
     * <b>체크포인트를 전진시키지 않고</b> 다음 주기에 다시 시도한다 — 빈 결과로 뭉개면 그 구간의 상품이 영원히 안 알려진다.
     *
     * @param limit {@code items} 최대 개수(1~100). {@code totalCount}·{@code until} 에는 영향이 없다.
     */
    NewProductBatch createdAfter(Instant since, int limit);

    /**
     * @param totalCount {@code since} 이후 들어온 상품 <b>전체</b> 개수. 🔴 알릴 개수는 이것이다({@code items} 수가 아니다).
     * @param until      매칭 전체의 최대 {@code createdAt}. 매칭 0건이면 요청한 {@code since} 그대로.
     *                   🔴 <b>상품 서비스의 시계</b>다 — 체크포인트는 이 값으로만 전진한다(자기 시계와 섞지 않는다).
     * @param items      앞쪽 {@code limit} 개. 문구("첫 상품 외 N-1개")·상세 이동용일 뿐이다.
     */
    record NewProductBatch(long totalCount, Instant until, List<NewProduct> items) {

        /**
         * 계약 위반은 여기서 막는다. 🔴 {@code until} 이 없는 응답을 받아들이면 체크포인트를 어디로 옮길지 모르고,
         * "개수는 있는데 상품이 없는" 응답이면 문구를 만들 수 없다. 둘 다 예외 → 호출자가 체크포인트를 안 옮긴다.
         */
        public NewProductBatch {
            if (until == null) {
                throw new IllegalArgumentException("신규 상품 피드 응답에 until 이 없다");
            }
            if (items == null) {
                throw new IllegalArgumentException("신규 상품 피드 응답에 items 가 없다");
            }
            if (totalCount < items.size() || (totalCount > 0 && items.isEmpty())) {
                throw new IllegalArgumentException(
                        "신규 상품 피드 응답이 계약과 어긋난다: totalCount=%d, items=%d".formatted(totalCount, items.size()));
            }
            items = List.copyOf(items);
        }

        public boolean isEmpty() {
            return totalCount == 0;
        }
    }

    /**
     * 알림 문구에 필요한 최소한만 받는다. 상품 전체를 끌고 오지 않는다.
     *
     * @param productId 지금 카탈로그의 상품 식별자(<b>문자열</b> — 숫자로 파싱하지 말 것).
     * @param asin      카탈로그 값 그대로. ⚠️ <b>null 일 수 있고 키가 아니다</b>(계약 개정) — 문구·이동 대상에 쓰지 말 것.
     * @param brand     null 일 수 있다.
     */
    record NewProduct(String productId, String asin, String name, String brand, Instant createdAt) {
    }
}
