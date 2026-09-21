package com.seoulection.product.admin.domain;

/**
 * 검수 중인 제품 한 건.
 *
 * <p>🔴 이게 있다 = 아직 사용자에게 보이지 않는다. 이 시스템에서는 <b>저장소가 곧 단계</b>라서
 * 공개 여부를 담는 필드가 없다 — products_catalog(Postgres)로 넘어가는 것 자체가 공개다.
 */
public record AdminProduct(String id, String name, String nameKo, String brand, String category) {
}
