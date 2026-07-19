package com.seoulection.recommendation.domain.exception;

public class RecommendationHistoryException extends RuntimeException {

    public enum Reason {
        INVALID_CURSOR("INVALID_RECOMMENDATION_CURSOR", "올바르지 않은 추천 이력 커서입니다."),
        INVALID_PAGE_SIZE("INVALID_PAGE_SIZE", "조회 개수는 1개 이상 50개 이하여야 합니다."),
        INVALID_FEEDBACK_SCORE(
                "INVALID_RECOMMENDATION_FEEDBACK_SCORE",
                "추천 피드백 점수는 0점부터 5점까지 0.5점 단위여야 합니다."
        ),
        FEEDBACK_ALREADY_SUBMITTED(
                "RECOMMENDATION_FEEDBACK_ALREADY_SUBMITTED",
                "이미 추천 피드백을 제출했습니다."
        ),
        RECOMMENDATION_BATCH_NOT_FOUND(
                "RECOMMENDATION_BATCH_NOT_FOUND",
                "추천 내역을 찾을 수 없습니다."
        );

        private final String code;
        private final String userMessage;

        Reason(String code, String userMessage) {
            this.code = code;
            this.userMessage = userMessage;
        }

        public String code() {
            return code;
        }

        public String userMessage() {
            return userMessage;
        }
    }

    private final Reason reason;

    public RecommendationHistoryException(Reason reason, String internalDetail) {
        super(internalDetail);
        this.reason = reason;
    }

    public RecommendationHistoryException(Reason reason, String internalDetail, Throwable cause) {
        super(internalDetail, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
