package com.seoulection.product.config;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.common.exception.CommonWebExceptionHandler;

import com.seoulection.like.domain.exception.ProductLikeException;
import com.seoulection.product.domain.exception.ProductException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 상품 및 좋아요 도메인의 HTTP 오류 매핑. */
@RestControllerAdvice
public class ProductExceptionAdvice extends CommonWebExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ProductExceptionAdvice.class);

    @ExceptionHandler(ProductException.class)
    public ResponseEntity<ApiResponse<Void>> handleProduct(ProductException e) {
        ProductException.Reason reason = e.reason();
        HttpStatus status = switch (reason) {
            case INVALID_PRODUCT_ID, INVALID_PRODUCT_QUERY -> HttpStatus.BAD_REQUEST;
            case PRODUCT_NOT_FOUND -> HttpStatus.NOT_FOUND;
        };
        if (status.is5xxServerError()) {
            log.error("상품/추천 처리 실패 reason={}: {}", reason, e.getMessage(), e);
        } else {
            log.info("상품/추천 요청 거절 reason={}: {}", reason, e.getMessage());
        }
        return ResponseEntity.status(status)
                .body(ApiResponse.fail(reason.code(), reason.userMessage()));
    }

    @ExceptionHandler(ProductLikeException.class)
    public ResponseEntity<ApiResponse<Void>> handleProductLike(ProductLikeException e) {
        ProductLikeException.Reason reason = e.reason();
        HttpStatus status = switch (reason) {
            case INVALID_USER_ID, INVALID_PRODUCT_ID, INVALID_CURSOR, INVALID_PAGE_SIZE ->
                    HttpStatus.BAD_REQUEST;
            case INVALID_CREATED_AT -> HttpStatus.INTERNAL_SERVER_ERROR;
        };

        if (status.is5xxServerError()) {
            log.error("상품 좋아요 처리 실패 reason={}: {}", reason, e.getMessage(), e);
            return ResponseEntity.status(status)
                    .body(ApiResponse.fail("INTERNAL_ERROR", "Something went wrong."));
        }

        log.info("상품 좋아요 요청 거절 reason={}: {}", reason, e.getMessage());
        return ResponseEntity.status(status)
                .body(ApiResponse.fail(reason.code(), reason.userMessage()));
    }

    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<ApiResponse<Void>> handleHttpStatus(org.springframework.web.server.ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(ApiResponse.fail(
            e.getStatusCode().value()==404 ? "RESOURCE_NOT_FOUND" : "ACCESS_DENIED", "The requested resource is unavailable."));
    }
}
