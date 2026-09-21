package com.seoulection.product.admin.application.port.out;

import com.seoulection.product.admin.domain.AdminProduct;

import java.util.Optional;

/**
 * 어드민 제품 쓰기의 나가는 문.
 *
 * <p>구현은 MongoDB 다 — 성분·특성이 Postgres 인 것과 다르다. 그건 읽기 모델이 아니라
 * 어드민과 사용자가 함께 쓰는 <b>참조 데이터</b>라서 CQRS 로 가르는 대상이 아니다.
 */
public interface AdminProductRepository {

    AdminProduct save(AdminProduct product);

    Optional<AdminProduct> findById(String id);
}
