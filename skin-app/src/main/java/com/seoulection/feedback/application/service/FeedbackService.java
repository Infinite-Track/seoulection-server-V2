package com.seoulection.feedback.application.service;

import com.seoulection.feedback.application.port.out.FeedbackRepository;
import com.seoulection.feedback.domain.entity.Feedback;
import com.seoulection.feedback.domain.entity.FeedbackSource;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * 추천에 대한 주관식 피드백. 비회원도 보낸다(공개 경로) — 게이트웨이가 유효한 토큰을 봤으면 회원 id 가 붙는다.
 */
@Service
@RequiredArgsConstructor
public class FeedbackService {

    private final FeedbackRepository repository;
    private final SkinReportRepository skinReportRepository;

    /**
     * @param skinReportId    회원이 보는 리포트 id(선택). 자기 리포트일 때만 남긴다 — 남의 id 를 적어 보내도 무시한다.
     * @param guestAnalysisId 비회원 분석 id(선택). 로그인한 요청에서는 무시한다(회원의 피드백은 리포트로 잇는다).
     */
    @Transactional
    public Long submit(Long userId, FeedbackSource source, String message, Long skinReportId, String guestAnalysisId) {
        Long ownedReportId = userId != null && skinReportId != null && ownsReport(userId, skinReportId) ? skinReportId : null;
        String guestId = userId == null ? guestAnalysisId : null;
        return repository.save(new Feedback(null, userId, ownedReportId, guestId, source, message.trim(), Instant.now()));
    }

    /** 이 회원이 이 리포트에 피드백을 보냈는가. 남의 리포트는 항상 false — 존재 여부가 정보가 되지 않게. */
    @Transactional(readOnly = true)
    public boolean hasSubmitted(Long userId, Long skinReportId) {
        return ownsReport(userId, skinReportId) && repository.existsRefinedOrMemberFeedback(userId, skinReportId);
    }

    private boolean ownsReport(Long userId, Long skinReportId) {
        return skinReportRepository.findById(skinReportId).map(report -> userId.equals(report.userId())).orElse(false);
    }
}
