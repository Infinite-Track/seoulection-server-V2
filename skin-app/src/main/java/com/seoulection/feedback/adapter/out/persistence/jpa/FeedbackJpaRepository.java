package com.seoulection.feedback.adapter.out.persistence.jpa;

import com.seoulection.feedback.domain.entity.FeedbackSource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;

interface FeedbackJpaRepository extends JpaRepository<FeedbackJpaEntity, Long> {

    boolean existsByUserIdAndSkinReportIdAndSourceIn(Long userId, Long skinReportId, Collection<FeedbackSource> sources);

    @Modifying
    @Query("""
            update FeedbackJpaEntity f
               set f.userId = :userId, f.skinReportId = :skinReportId
             where f.guestAnalysisId = :guestAnalysisId and f.userId is null
            """)
    int attachGuestFeedback(@Param("guestAnalysisId") String guestAnalysisId,
                            @Param("userId") Long userId,
                            @Param("skinReportId") Long skinReportId);

    @Modifying
    @Query("delete from FeedbackJpaEntity f where f.userId = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
