package com.seoulection.product.domain.exception;

public class ProductException extends RuntimeException {

    public enum Reason {
        INVALID_PRODUCT_ID("INVALID_PRODUCT_ID", "That product ID isn't valid."),
        INVALID_PRODUCT_QUERY("INVALID_PRODUCT_QUERY", "Those product search options aren't valid."),
        PRODUCT_NOT_FOUND("PRODUCT_NOT_FOUND", "We couldn't find that product."),
        SKIN_REPORT_NOT_FOUND("SKIN_REPORT_NOT_FOUND", "We couldn't find that skin analysis."),
        SKIN_REPORT_FORBIDDEN("SKIN_REPORT_FORBIDDEN", "You don't have access to that skin analysis."),
        GUEST_RECOMMENDATION_LOGIN_REQUIRED(
                "GUEST_RECOMMENDATION_LOGIN_REQUIRED",
                "Please log in to get product recommendations."
        ),
        RECOMMENDATION_UNAVAILABLE("RECOMMENDATION_UNAVAILABLE", "Recommendations are temporarily unavailable.");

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

    public ProductException(Reason reason, String internalDetail) {
        super(internalDetail);
        this.reason = reason;
    }

    public ProductException(Reason reason, String internalDetail, Throwable cause) {
        super(internalDetail, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
