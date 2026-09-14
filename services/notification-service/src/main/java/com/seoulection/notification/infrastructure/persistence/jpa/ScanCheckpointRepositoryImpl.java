package com.seoulection.notification.infrastructure.persistence.jpa;

import com.seoulection.notification.domain.repository.ScanCheckpointRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ScanCheckpointRepositoryImpl implements ScanCheckpointRepository {

    /** 지금은 신규 상품 스캔 하나뿐이다. 종류가 늘면 이름으로 가른다. */
    private static final String NEW_PRODUCTS = "new-products";

    private final ScanCheckpointJpaRepository jpaRepository;

    @Override
    @Transactional(readOnly = true)
    public Optional<Instant> lastScannedAt() {
        return jpaRepository.findById(NEW_PRODUCTS).map(ScanCheckpointJpaEntity::lastScannedAt);
    }

    @Override
    @Transactional
    public void initializeIfAbsent(Instant baseline) {
        if (jpaRepository.findById(NEW_PRODUCTS).isEmpty()) {
            jpaRepository.save(new ScanCheckpointJpaEntity(NEW_PRODUCTS, baseline));
        }
    }

    @Override
    @Transactional
    public void advanceTo(Instant scannedAt) {
        jpaRepository.findById(NEW_PRODUCTS).ifPresent(entity -> entity.advanceTo(scannedAt));
    }

}
