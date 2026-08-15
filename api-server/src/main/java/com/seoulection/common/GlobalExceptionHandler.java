package com.seoulection.common;

import com.seoulection.common.ratelimit.RateLimitExceededException;
import com.seoulection.like.domain.exception.ProductLikeException;
import com.seoulection.legal.application.ConsentRequiredException;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.recommendation.domain.exception.RecommendationHistoryException;
import com.seoulection.skin.domain.exception.SkinAnalysisException;
import com.seoulection.skin.domain.exception.SkinAnalysisException.Reason;
import com.seoulection.user.domain.exception.AuthException;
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
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 현재 법률 문서 버전의 필수 동의가 없어 피부 분석을 처리할 수 없음 → 403. */
    @ExceptionHandler(ConsentRequiredException.class)
    public ResponseEntity<ApiResponse<Void>> handleConsentRequired(ConsentRequiredException e) {
        log.info("필수 동의 없음: {}", e.missing());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.fail("CONSENT_REQUIRED", "Please accept the required items to continue with skin analysis."));
    }

    /**
     * 피부 분석 실패 → 원인({@link Reason})별로 상태코드를 가른다.
     * 사용자에겐 {@link Reason#userMessage()}만 노출하고, 내부 상세는 로그로만 남긴다.
     */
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

    /** 로그인(세션) 필요한데 인증 정보 없음 → 401 */
    @ExceptionHandler(UnauthenticatedException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnauthenticated(UnauthenticatedException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.fail("UNAUTHENTICATED", e.getMessage()));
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

    /**
     * 인증·계정 실패 → 원인({@link AuthException.Reason})별 상태코드.
     * 내부 상세(어떤 이메일/무엇이 틀렸는지)는 로그로만 남기고, 사용자에겐 userMessage만 노출.
     */
    @ExceptionHandler(AuthException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuth(AuthException e) {
        AuthException.Reason reason = e.reason();
        HttpStatus status = switch (reason) {
            case INVALID_CREDENTIALS -> HttpStatus.UNAUTHORIZED;   // 401 자격증명 오류
            case DUPLICATE_EMAIL -> HttpStatus.CONFLICT;           // 409 리소스 충돌
            case INVALID_PASSWORD -> HttpStatus.BAD_REQUEST;       // 400 토큰은 멀쩡, 본문 값이 틀림
            // 400 — 실패가 아니라 "한 단계 더": 클라이언트가 가입 정보를 받아 같은 토큰으로 재요청한다.
            // ⚠️ 401을 주지 말 것. 프론트가 "로그인 만료"로 오해해 토큰 갱신을 시도한다(INVALID_PASSWORD와 같은 이유).
            case SIGNUP_INFO_REQUIRED -> HttpStatus.BAD_REQUEST;
        };
        log.info("인증 실패 reason={}: {}", reason, e.getMessage());
        return ResponseEntity.status(status)
                .body(ApiResponse.fail(reason.code(), reason.userMessage()));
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

    /** 요청 바디 검증 실패(@Valid) → 400. 첫 필드 오류 메시지를 사용자에게 노출. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .findFirst().map(fe -> fe.getDefaultMessage()).orElse("That input isn't valid.");
        return ResponseEntity.badRequest().body(ApiResponse.fail("INVALID_INPUT", msg));
    }

    /**
     * 요청 본문을 읽지 못함 → 400. 목록 밖 enum 값(예: {@code "FOO"})처럼 JSON 역직렬화가 실패하는 경우가 여기 온다.
     * 이 핸들러가 없으면 catch-all {@code Exception}이 삼켜 <b>500으로 새므로</b>(잘못된 입력을 500으로 주는 건 계약 위반),
     * 400 {@code INVALID_INPUT}로 떨군다. 내부 상세(어느 필드·어떤 값)는 노출하지 않는다.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotReadable(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.fail("INVALID_INPUT", "We couldn't read the request body. Check that the values are allowed."));
    }

    /** 경로 변수·쿼리 파라미터 형식 오류(UUID 등) → 400 */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(
            MethodArgumentTypeMismatchException e
    ) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.fail("INVALID_INPUT", "A value in the request has the wrong format."));
    }

    /** 잘못된 입력(이미지 누락, 형식 오류 등) → 400 */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException e) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.fail("INVALID_INPUT", e.getMessage()));
    }

    /** 이미지 파트 자체가 누락된 요청 → 400 */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingPart(MissingServletRequestPartException e) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.fail("INVALID_INPUT", "Please attach a selfie image."));
    }

    /** 업로드 용량 초과 → 413 */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxSize(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE) // 구 PAYLOAD_TOO_LARGE (Boot 4/Spring 7에서 개명·deprecated)
                .body(ApiResponse.fail("FILE_TOO_LARGE", "That image is too large (5MB max)."));
    }

    /**
     * 토큰 저장소(Redis) 접근 실패 → 503. <b>401이 아니다.</b>
     *
     * <p>401을 주면 클라이언트가 "로그인이 만료됐다"고 오해해 갱신을 시도하고, 그것도 실패해
     * 결국 사용자를 로그아웃시켜 버린다. Redis가 잠깐 죽은 것뿐인데 전 사용자가 튕겨나가는 건 과잉 피해다.
     * 503은 "서버 문제이니 잠시 후 재시도하라"는 정직한 신호다.
     *
     * <p>이건 컨트롤러 구역(로그인·갱신)용이다. 보호 엔드포인트는 저장소 조회가 <b>필터 안</b>에서
     * 일어나 여기 닿지 못하므로, {@code JwtAuthenticationFilter}가 같은 응답을 직접 쓴다.
     */
    @ExceptionHandler({RedisConnectionFailureException.class, RedisSystemException.class, QueryTimeoutException.class})
    public ResponseEntity<ApiResponse<Void>> handleStoreUnavailable(RuntimeException e) {
        log.error("토큰 저장소 접근 실패", e); // 내부 상세(주소·스택)는 로그로만
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.fail("SERVICE_UNAVAILABLE", "Something went wrong. Please try again shortly."));
    }

    /** 예상치 못한 서버 오류 → 500 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception e) {
        log.error("처리되지 않은 예외", e); // 사용자에겐 상세를 숨기되, 서버 로그엔 남긴다
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.fail("INTERNAL_ERROR", "Something went wrong. Please try again shortly."));
    }
}
