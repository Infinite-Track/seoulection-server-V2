package com.seoulection.demo.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DemoFaceProfileJpaRepository extends JpaRepository<DemoFaceProfileJpaEntity, String> {

    List<DemoFaceProfileJpaEntity> findByActiveTrueOrderBySortOrderAscCodeAsc();

    List<DemoFaceProfileJpaEntity> findByActiveTrueAndCodeInOrderBySortOrderAscCodeAsc(List<String> codes);
}
