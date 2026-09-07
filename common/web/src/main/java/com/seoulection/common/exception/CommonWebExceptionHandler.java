package com.seoulection.common.exception;

import com.seoulection.common.response.ApiResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 컨트롤러 전역 예외 처리. 모든 에러를 {@link ApiResponse} 실패 포맷으로 통일한다.
 */
// 서비스별 예외 처리를 우선하고, API 서버의 동명 핸들러와 빈 이름을 구분한다.
public abstract class CommonWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(CommonWebExceptionHandler.class);

    /**
     * 도메인 실패 → 사유가 정한 상태코드.
     *
     * <p>예외 타입마다 핸들러를 두지 않는다. 그러면 이 파일이 모든 도메인을 import하게 되고,
     * 모든 도메인이 common을 참조하는 상황에서 그건 순환이다. {@link DomainException} 하나만
     * 알면 도메인이 늘어도 여기는 그대로다.
     *
     * <p>사용자에게는 userMessage()만 나가고 내부 상세는 로그로만 남는다. 5xx는 우리 쪽 문제라
     * 스택까지, 4xx는 사용자가 고칠 수 있는 것이라 정보성으로 기록한다.
     */
    @ExceptionHandler(DomainException.class)
    public ResponseEntity<ApiResponse<Void>> handleDomain(DomainException e) {
        HttpStatus status = toHttpStatus(e.errorStatus());
        if (status.is5xxServerError()) {
            log.error("도메인 실패 code={}: {}", e.code(), e.getMessage(), e);
        } else {
            log.info("도메인 요청 거절 code={}: {}", e.code(), e.getMessage());
        }
        return ResponseEntity.status(status).body(ApiResponse.fail(e.code(), e.userMessage()));
    }

    private HttpStatus toHttpStatus(ErrorStatus status) {
        return switch (status) {
            case BAD_REQUEST -> HttpStatus.BAD_REQUEST;
            case UNAUTHORIZED -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case INTERNAL -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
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

    /** DB·외부 저장소의 일시적 timeout은 503으로 통일한다. */
    @ExceptionHandler(QueryTimeoutException.class)
    public ResponseEntity<ApiResponse<Void>> handleStoreUnavailable(RuntimeException e) {
        log.error("토큰 저장소 접근 실패", e); // 내부 상세(주소·스택)는 로그로만
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.fail("SERVICE_UNAVAILABLE", "Something went wrong. Please try again shortly."));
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

    /** 예상치 못한 서버 오류 → 500 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception e) {
        log.error("처리되지 않은 예외", e); // 사용자에겐 상세를 숨기되, 서버 로그엔 남긴다
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.fail("INTERNAL_ERROR", "Something went wrong. Please try again shortly."));
    }
}
