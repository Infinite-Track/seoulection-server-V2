package com.seoulection.product.domain.exception;

public class ProductException extends RuntimeException {

    public enum Reason {
        INVALID_PRODUCT_ID("INVALID_PRODUCT_ID", "올바르지 않은 상품 ID입니다."),
        INVALID_PRODUCT_QUERY("INVALID_PRODUCT_QUERY", "올바르지 않은 상품 조회 조건입니다."),
        PRODUCT_NOT_FOUND("PRODUCT_NOT_FOUND", "상품을 찾을 수 없습니다."),
        SKIN_REPORT_NOT_FOUND("SKIN_REPORT_NOT_FOUND", "피부 분석 결과를 찾을 수 없습니다."),
        SKIN_REPORT_FORBIDDEN("SKIN_REPORT_FORBIDDEN", "해당 피부 분석 결과에 접근할 수 없습니다."),
        RECOMMENDATION_UNAVAILABLE("RECOMMENDATION_UNAVAILABLE", "추천 서비스를 일시적으로 사용할 수 없습니다.");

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
