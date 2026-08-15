package com.seoulection.recommendation.domain.exception;

public class RecommendationHistoryException extends RuntimeException {

    public enum Reason {
        INVALID_CURSOR("INVALID_RECOMMENDATION_CURSOR", "That recommendation history cursor isn't valid."),
        INVALID_PAGE_SIZE("INVALID_PAGE_SIZE", "Page size must be between 1 and 50."),
        RECOMMENDATION_ITEM_NOT_FOUND(
                "RECOMMENDATION_ITEM_NOT_FOUND",
                "We couldn't find that recommendation."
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
