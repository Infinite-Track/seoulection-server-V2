package com.seoulection.skin.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SkinAnalysisRequestJpaRepository extends JpaRepository<SkinAnalysisRequestJpaEntity, String> {
    Optional<SkinAnalysisRequestJpaEntity> findByRequestIdAndUserId(String requestId, Long userId);

    /** 회원 탈퇴 — 이 사용자의 요청 id 들. Mongo 에서 요청 단위로 묶인 원문(그림자 호출)을 지우는 데 쓴다. */
    @Query("select request.requestId from SkinAnalysisRequestJpaEntity request where request.userId = :userId")
    List<String> findRequestIdsByUserId(@Param("userId") Long userId);

    /** 회원 탈퇴 — 이 사용자의 분석 요청을 전부 지운다(리포트가 없는 PENDING 행 포함). 멱등. @return 지운 건수 */
    @Modifying
    @Query("delete from SkinAnalysisRequestJpaEntity request where request.userId = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
