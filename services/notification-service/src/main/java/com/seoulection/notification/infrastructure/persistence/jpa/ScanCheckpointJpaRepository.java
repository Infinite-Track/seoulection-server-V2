package com.seoulection.notification.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * ⚠️ 별도 파일이어야 한다. 구현 클래스 안의 <b>중첩 인터페이스로 두면 Spring Data 가 스캔하지 않아</b>
 * "No qualifying bean" 으로 컨텍스트가 죽는다(2026-09-02 실측).
 */
interface ScanCheckpointJpaRepository extends JpaRepository<ScanCheckpointJpaEntity, String> {
}
