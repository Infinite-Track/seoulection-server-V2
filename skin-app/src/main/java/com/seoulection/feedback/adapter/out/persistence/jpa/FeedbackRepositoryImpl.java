package com.seoulection.feedback.adapter.out.persistence.jpa;

import com.seoulection.feedback.application.port.out.FeedbackRepository;
import com.seoulection.feedback.domain.entity.Feedback;
import com.seoulection.feedback.domain.entity.FeedbackSource;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.EnumSet;

/** 피드백 저장소 포트의 JPA 어댑터. */
@Repository
@RequiredArgsConstructor
public class FeedbackRepositoryImpl implements FeedbackRepository {

    private final FeedbackJpaRepository jpaRepository;

    @Override
    public Long save(Feedback feedback) {
        return jpaRepository.save(FeedbackJpaEntity.from(feedback)).id();
    }

    @Override
    public boolean existsRefinedOrMemberFeedback(Long userId, Long skinReportId) {
        return jpaRepository.existsByUserIdAndSkinReportIdAndSourceIn(userId, skinReportId,
                EnumSet.of(FeedbackSource.REFINED_RECOMMENDATION, FeedbackSource.MEMBER_RECOMMENDATION));
    }

    @Override
    public int attachGuestFeedback(String guestAnalysisId, Long userId, Long skinReportId) {
        return jpaRepository.attachGuestFeedback(guestAnalysisId, userId, skinReportId);
    }

    @Override
    public int deleteAllByUserId(Long userId) {
        return jpaRepository.deleteAllByUserId(userId);
    }
}
