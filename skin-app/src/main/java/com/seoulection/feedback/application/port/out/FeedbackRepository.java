package com.seoulection.feedback.application.port.out;

import com.seoulection.feedback.domain.entity.Feedback;

public interface FeedbackRepository {

    Long save(Feedback feedback);

    /**
     * 이 회원이 이 리포트의 추천(설문까지 더한 것)에 피드백을 보낸 적이 있는가.
     * 비회원 "사진만 추천" 단계(PHOTO_RECOMMENDATION)의 피드백은 다른 추천에 대한 것이라 세지 않는다.
     */
    boolean existsRefinedOrMemberFeedback(Long userId, Long skinReportId);

    /**
     * 비회원으로 보낸 피드백을 로그인한 회원·저장된 리포트에 이어 붙인다(claim 시점).
     * 아직 회원이 없는 행만 바꾼다. @return 바뀐 행 수
     */
    int attachGuestFeedback(String guestAnalysisId, Long userId, Long skinReportId);

    /** 회원 탈퇴 — 이 회원의 피드백을 지운다. @return 지운 행 수 */
    int deleteAllByUserId(Long userId);
}
