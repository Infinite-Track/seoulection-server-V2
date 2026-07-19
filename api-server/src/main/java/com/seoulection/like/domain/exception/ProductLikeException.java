package com.seoulection.like.domain.exception;

public class ProductLikeException extends RuntimeException {

    public enum Reason {

        INVALID_USER_ID(
                "INVALID_USER_ID",
                "올바르지 않은 사용자입니다."
        ),

        INVALID_PRODUCT_ID(
                "INVALID_PRODUCT_ID",
                "올바르지 않은 상품입니다."
        ),

        INVALID_CREATED_AT(
                "INVALID_CREATED_AT",
                "올바르지 않은 좋아요 정보입니다."
        ),

        INVALID_CURSOR(
                "INVALID_CURSOR",
                "좋아요 이력 커서가 올바르지 않습니다."
        ),

        INVALID_PAGE_SIZE(
                "INVALID_PAGE_SIZE",
                "좋아요 이력 조회 개수가 올바르지 않습니다."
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
