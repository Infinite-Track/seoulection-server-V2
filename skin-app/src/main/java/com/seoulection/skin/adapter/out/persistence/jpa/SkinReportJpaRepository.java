package com.seoulection.skin.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA 리포지토리(영속성 엔티티 전용, 내부용).
 * 도메인 포트 {@code SkinReportRepository}는 {@link SkinReportRepositoryImpl}이 이걸 감싸 구현한다.
 */
public interface SkinReportJpaRepository extends JpaRepository<SkinReportJpaEntity, Long> {

    /** 최신 리포트 하나. {@code First}라 LIMIT 1이 나가므로 이력 전체를 읽어오지 않는다. */
    Optional<SkinReportJpaEntity> findFirstByUserIdOrderByAnalyzedAtDesc(Long userId);

    /** 만료 알림 대상 — 사용자별 최신 리포트 중 기준일을 넘긴 것. 스케줄러 인스턴스가 여럿이어도 겹치지 않게 행을 잠근다. */
    @Query(value = """
            select report.*
            from skin_report report
            where report.analyzed_at <= :expiredBefore
              and not exists (
                  select 1 from skin_report newer
                  where newer.user_id = report.user_id
                    and newer.analyzed_at > report.analyzed_at
              )
              and (report.expired_last_sent_at is null
                   or report.expired_last_sent_at <= :remindBefore)
            order by report.analyzed_at
            limit :batchSize
            for update skip locked
            """, nativeQuery = true)
    List<SkinReportJpaEntity> lockExpiredLatestReports(
            @Param("expiredBefore") Instant expiredBefore,
            @Param("remindBefore") Instant remindBefore,
            @Param("batchSize") int batchSize);

    @Query("select report.rawId from SkinReportJpaEntity report where report.userId = :userId and report.rawId is not null")
    List<String> findRawIdsByUserId(@Param("userId") Long userId);

    @Modifying
    @Query("delete from SkinReportJpaEntity report where report.userId = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
