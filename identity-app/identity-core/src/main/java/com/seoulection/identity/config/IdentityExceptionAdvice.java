package com.seoulection.identity.config;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.configuration.web.CommonWebExceptionHandler;
import com.seoulection.identity.auth.domain.exception.AuthException;
import com.seoulection.identity.legal.domain.exception.ConsentRequiredException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * identity 가 소유한 예외의 응답 매핑.
 *
 * <p><b>왜 여기 있나:</b> {@code @RestControllerAdvice} 는 <b>한 Spring 컨텍스트 안에서만</b> 동작한다.
 * 서비스가 나뉘면 하나의 핸들러가 여러 서비스를 커버할 수 없으므로, <b>예외 타입이 사는 서비스가 그 처리도 갖는다.</b>
 * 이전에는 api-server 의 {@code GlobalExceptionHandler} 가 이 둘을 처리했다(2026-09-01 이전).
 *
 * <p>🔴 <b>상태코드와 {@code error.code} 는 분리 이전과 같아야 한다</b>(계약 불변 INV-3·INV-4).
 * 여기서 값을 "개선"하면 프론트의 오류 분기가 조용히 어긋난다.
 */
@Order(0) // 공통 catch-all보다 서비스의 구체적인 예외 처리를 우선한다.
@RestControllerAdvice
public class IdentityExceptionAdvice extends CommonWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(IdentityExceptionAdvice.class);

    @ExceptionHandler(AuthException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuth(AuthException e) {
        AuthException.Reason reason = e.reason();
        HttpStatus status = switch (reason) {
            case INVALID_CREDENTIALS -> HttpStatus.UNAUTHORIZED;   // 401 자격증명 오류
            case DUPLICATE_EMAIL -> HttpStatus.CONFLICT;           // 409 리소스 충돌
            case INVALID_PASSWORD -> HttpStatus.BAD_REQUEST;       // 400 토큰은 멀쩡, 본문 값이 틀림
            case SIGNUP_INFO_REQUIRED -> HttpStatus.BAD_REQUEST;
        };
        log.info("인증 실패 reason={}: {}", reason, e.getMessage());
        return ResponseEntity.status(status).body(ApiResponse.fail(reason.name(), reason.userMessage()));
    }

    @ExceptionHandler(ConsentRequiredException.class)
    public ResponseEntity<ApiResponse<Void>> handleConsentRequired(ConsentRequiredException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.fail("CONSENT_REQUIRED",
                        "Please accept the required items to continue with skin analysis."));
    }
}
