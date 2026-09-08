package com.seoulection.productevent.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductEventJpaRepository extends JpaRepository<ProductEventJpaEntity, Long> {
}
