package com.seoulection.productevent.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductEventJpaRepository extends JpaRepository<ProductEventJpaEntity, Long> {

    @Modifying
    @Query("update ProductEventJpaEntity event set event.userId = null where event.userId = :userId")
    int detachUser(@Param("userId") Long userId);
}
