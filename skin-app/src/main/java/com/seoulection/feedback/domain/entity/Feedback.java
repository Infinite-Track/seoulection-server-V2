package com.seoulection.feedback.domain.entity;

import java.time.Instant;

/**
 * 주관식 피드백 한 건.
 *
 * @param userId          보낸 회원. 비회원이면 null.
 * @param skinReportId    회원이 피드백한 시점의 리포트. 비회원·리포트 없는 화면이면 null.
 * @param guestAnalysisId 비회원 분석 id(claim 토큰의 jti). 로그인해 저장하면 이 값으로 찾아 회원·리포트에 이어 붙인다.
 */
public record Feedback(Long id, Long userId, Long skinReportId, String guestAnalysisId,
                       FeedbackSource source, String message, Instant createdAt) {
}
