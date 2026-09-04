package com.seoulection.common.web;

import com.seoulection.common.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * <b>도메인을 모르는</b> 예외 처리 — 모든 서비스가 공유한다.
 *
 * <p><b>왜 공통인가:</b> 검증 실패·본문 파싱 오류·용량 초과의 응답 형식이 서비스마다 다르면
 * 프론트가 서비스별로 분기해야 한다. 복제하면 반드시 갈린다.
 *
 * <p><b>도메인 예외는 여기 두지 않는다.</b> {@code @RestControllerAdvice} 는 한 컨텍스트 안에서만
 * 동작하므로, 예외 타입이 사는 서비스가 그 처리도 갖는다. 각 서비스는 자기 advice 를 따로 둔다.
 *
 * <p>🔴 {@code @Order(LOWEST_PRECEDENCE)} 를 빼지 말 것. 여기 catch-all({@code Exception})이 있어서,
 * 우선순위를 낮추지 않으면 <b>도메인 advice 보다 먼저 잡아 전부 500 으로 바꾼다.</b>
 *
 * <p>⚠️ 이 catch-all 은 {@code ResponseStatusException} 처럼 <b>스스로 상태코드를 들고 있는 예외</b>도
 * 삼킨다(likely-mistakes #32). 알려진 문제이며, 고치면 기존 응답이 바뀌므로 별도 결정 사항이다.
 */
@Order(Ordered.LOWEST_PRECEDENCE)
@RestControllerAdvice
public class CommonExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(CommonExceptionHandler.class);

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

    /** 예상치 못한 서버 오류 → 500 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception e) {
        log.error("처리되지 않은 예외", e); // 사용자에겐 상세를 숨기되, 서버 로그엔 남긴다
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.fail("INTERNAL_ERROR", "Something went wrong. Please try again shortly."));
    }
}
