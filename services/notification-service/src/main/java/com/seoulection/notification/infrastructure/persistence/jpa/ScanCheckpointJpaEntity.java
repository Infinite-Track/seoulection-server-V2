package com.seoulection.notification.infrastructure.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** "어디까지 확인했나". 이름당 한 행이다. */
@Entity
@Table(name = "scan_checkpoint")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ScanCheckpointJpaEntity {

    @Id
    @Column(length = 64)
    private String name;

    @Column(name = "last_scanned_at", nullable = false)
    private Instant lastScannedAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    ScanCheckpointJpaEntity(String name, Instant lastScannedAt) {
        this.name = name;
        this.lastScannedAt = lastScannedAt;
        this.updatedAt = Instant.now();
    }

    Instant lastScannedAt() {
        return lastScannedAt;
    }

    void advanceTo(Instant at) {
        // ⚠️ 뒤로 가지 않는다. 동시에 두 주기가 돌더라도 체크포인트가 되감기면 재알림이 생긴다.
        if (at.isAfter(lastScannedAt)) {
            this.lastScannedAt = at;
            this.updatedAt = Instant.now();
        }
    }
}
