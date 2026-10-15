package com.seoulection.skin.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA 리포지토리(영속성 엔티티 전용, 내부용).
 * 도메인 포트 {@code SkinReportRepository}는 {@link SkinReportRepositoryImpl}이 이걸 감싸 구현한다.
 */
interface SkinReportJpaRepository extends JpaRepository<SkinReportJpaEntity, Long> {

    /** 최신 리포트 하나. {@code First}라 LIMIT 1이 나가므로 이력 전체를 읽어오지 않는다. */
    Optional<SkinReportJpaEntity> findFirstByUserIdOrderByAnalyzedAtDesc(Long userId);

    @Query("select report.rawId from SkinReportJpaEntity report where report.userId = :userId and report.rawId is not null")
    List<String> findRawIdsByUserId(@Param("userId") Long userId);

    @Modifying
    @Query("delete from SkinReportJpaEntity report where report.userId = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
