package com.seoulection.like.domain.exception;

public class ProductLikeException extends RuntimeException {

    public enum Reason {

        INVALID_USER_ID(
                "INVALID_USER_ID",
                "That user isn't valid."
        ),

        INVALID_PRODUCT_ID(
                "INVALID_PRODUCT_ID",
                "That product isn't valid."
        ),

        INVALID_CREATED_AT(
                "INVALID_CREATED_AT",
                "That saved-product information isn't valid."
        ),

        INVALID_CURSOR(
                "INVALID_CURSOR",
                "That saved-products cursor isn't valid."
        ),

        INVALID_PAGE_SIZE(
                "INVALID_PAGE_SIZE",
                "That saved-products page size isn't valid."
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

    public ProductLikeException(
            Reason reason,
            String internalDetail
    ) {
        super(internalDetail);
        this.reason = reason;
    }

    public ProductLikeException(
            Reason reason,
            String internalDetail,
            Throwable cause
    ) {
        super(internalDetail, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
