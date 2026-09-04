package com.seoulection.common;

import com.seoulection.common.security.UnauthenticatedException;
import com.seoulection.common.ratelimit.RateLimitExceededException;
import com.seoulection.like.domain.exception.ProductLikeException;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.recommendation.domain.exception.RecommendationHistoryException;
import com.seoulection.skin.domain.exception.ConsentNotSatisfiedException;
import com.seoulection.skin.domain.exception.SkinAnalysisException;
import com.seoulection.skin.domain.exception.SkinAnalysisException.Reason;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * 컨트롤러 전역 예외 처리. 모든 에러를 {@link ApiResponse} 실패 포맷으로 통일한다.
 */
// ⚠️ ConsentRequiredException·AuthException 핸들러는 여기 없다 — 그 예외들이 identity-service 로 떠났다(2026-09-01).
//    identity 는 자기 advice 로 같은 상태코드·같은 error.code 를 낸다. MSA 에서는 예외 타입이 사는 서비스가
//    그 처리도 갖는다 — @RestControllerAdvice 는 한 컨텍스트 안에서만 동작하기 때문이다.
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);


    /**
     * 피부 분석 실패 → 원인({@link Reason})별로 상태코드를 가른다.
     * 사용자에겐 {@link Reason#userMessage()}만 노출하고, 내부 상세는 로그로만 남긴다.
     */
    /**
     * 동의가 확인되지 않아 분석을 진행하지 않았다.
     *
     * <p>🔴 <b>"동의 안 함"과 "확인 불가"를 다른 응답으로 가른다.</b> 사용자가 할 수 있는 일이 다르다 —
     * 앞은 동의하면 해결되고, 뒤는 기다리는 것 말고 없다. 뭉개면 이미 한 동의를 계속 다시 하려 든다.
     *
     * <p>403/CONSENT_REQUIRED 는 identity 분리 이전과 <b>같은 응답</b>이다(계약 불변, INV-3·INV-4).
     */
    @ExceptionHandler(ConsentNotSatisfiedException.class)
    public ResponseEntity<ApiResponse<Void>> handleConsentNotSatisfied(ConsentNotSatisfiedException e) {
        if (e.isUnavailable()) {
            log.error("동의 확인 불가 — 분석을 진행하지 않았다", e);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.fail("CONSENT_CHECK_UNAVAILABLE",
                            "We couldn't verify your consent right now. Please try again shortly."));
        }
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.fail("CONSENT_REQUIRED",
                        "Please accept the required items to continue with skin analysis."));
    }

    @ExceptionHandler(SkinAnalysisException.class)
    public ResponseEntity<ApiResponse<Void>> handleSkinAnalysis(SkinAnalysisException e) {
        Reason reason = e.reason();
        HttpStatus status = switch (reason) {
            case NO_FACE, BAD_IMAGE -> HttpStatus.BAD_REQUEST;                 // 사용자가 고칠 수 있음
            case ANALYZER_AUTH, ANALYZER_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE; // 우리 쪽 문제
        };
        // 서버 측 문제(503)는 주의 깊게, 사용자 측 문제(400)는 정보성으로 기록
        if (status.is5xxServerError()) {
            log.error("피부 분석 실패 reason={}: {}", reason, e.getMessage(), e);
        } else {
            log.info("피부 분석 거절 reason={}: {}", reason, e.getMessage());
        }
        return ResponseEntity.status(status)
                .body(ApiResponse.fail(reason.code(), reason.userMessage()));
    }


    /**
     * 호출 횟수 제한 초과 → 429.
     *
     * <p><b>{@code Retry-After}를 반드시 붙인다.</b> 없으면 클라이언트는 언제 풀리는지 알 방법이 없어
     * 계속 두드리는 수밖에 없고, 그게 재시도 폭풍이 된다.
     */
    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleRateLimit(RateLimitExceededException e) {
        log.info("횟수 제한 초과: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(e.retryAfter().toSeconds()))
                .body(ApiResponse.fail("RATE_LIMITED", e.userMessage()));
    }


    /** 상품/추천 실패 → 원인별 상태코드. */
    @ExceptionHandler(ProductException.class)
    public ResponseEntity<ApiResponse<Void>> handleProduct(ProductException e) {
        ProductException.Reason reason = e.reason();
        HttpStatus status = switch (reason) {
            case INVALID_PRODUCT_ID, INVALID_PRODUCT_QUERY, SKIN_REPORT_NOT_FOUND -> HttpStatus.BAD_REQUEST;
            case PRODUCT_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case SKIN_REPORT_FORBIDDEN, GUEST_RECOMMENDATION_LOGIN_REQUIRED -> HttpStatus.FORBIDDEN;
            case RECOMMENDATION_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
        if (status.is5xxServerError()) {
            log.error("상품/추천 처리 실패 reason={}: {}", reason, e.getMessage(), e);
        } else {
            log.info("상품/추천 요청 거절 reason={}: {}", reason, e.getMessage());
        }
        return ResponseEntity.status(status)
                .body(ApiResponse.fail(reason.code(), reason.userMessage()));
    }

    /** 상품 좋아요 실패 → 원인별 상태코드. */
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

    /** 추천 이력 커서·페이지 요청 오류 → 400. */
    @ExceptionHandler(RecommendationHistoryException.class)
    public ResponseEntity<ApiResponse<Void>> handleRecommendationHistory(
            RecommendationHistoryException e
    ) {
        RecommendationHistoryException.Reason reason = e.reason();
        HttpStatus status = switch (reason) {
            case INVALID_CURSOR, INVALID_PAGE_SIZE -> HttpStatus.BAD_REQUEST;
            case RECOMMENDATION_ITEM_NOT_FOUND -> HttpStatus.NOT_FOUND;
        };
        log.info("추천 이력 요청 거절 reason={}: {}", reason, e.getMessage());
        return ResponseEntity.status(status)
                .body(ApiResponse.fail(reason.code(), reason.userMessage()));
    }








}
