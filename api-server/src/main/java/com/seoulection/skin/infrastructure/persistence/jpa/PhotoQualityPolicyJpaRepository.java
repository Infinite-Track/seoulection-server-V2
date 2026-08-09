package com.seoulection.skin.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA 리포지토리(영속성 엔티티 전용, 내부용). */
interface PhotoQualityPolicyJpaRepository extends JpaRepository<PhotoQualityPolicyJpaEntity, Long> {
}
