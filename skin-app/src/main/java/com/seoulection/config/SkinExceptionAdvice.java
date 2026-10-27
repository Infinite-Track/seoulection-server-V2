package com.seoulection.config;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.configuration.web.CommonWebExceptionHandler;

import com.seoulection.skin.domain.exception.ConsentNotSatisfiedException;
import com.seoulection.skin.domain.exception.GuestAnalysisAlreadyClaimedException;
import com.seoulection.skin.domain.exception.SkinAnalysisException;
import com.seoulection.skin.domain.exception.SkinAnalysisException.Reason;
import com.seoulection.skin.domain.exception.SurveyNotSubmittedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 컨트롤러 전역 예외 처리. 모든 에러를 {@link ApiResponse} 실패 포맷으로 통일한다.
 */
// ⚠️ ConsentRequiredException·AuthException 핸들러는 여기 없다 — 그 예외들이 identity-app 로 떠났다(2026-09-01).
//    identity 는 자기 advice 로 같은 상태코드·같은 error.code 를 낸다. MSA 에서는 예외 타입이 사는 서비스가
//    그 처리도 갖는다 — @RestControllerAdvice 는 한 컨텍스트 안에서만 동작하기 때문이다.
@Order(0) // 공통 catch-all보다 서비스의 구체적인 예외 처리를 우선한다.
@RestControllerAdvice
public class SkinExceptionAdvice extends CommonWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(SkinExceptionAdvice.class);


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

    /** 설문만 리포트를 만들려는데 저장된 설문 답이 없다 → 400. 프론트는 설문을 먼저 제출한다. */
    @ExceptionHandler(SurveyNotSubmittedException.class)
    public ResponseEntity<ApiResponse<Void>> handleSurveyNotSubmitted(SurveyNotSubmittedException e) {
        log.info("설문 리포트 거절: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.fail("SURVEY_REQUIRED", "Please answer the survey first."));
    }

    /** 이미 저장한 비회원 분석 티켓을 다시 보냈다 — 리포트가 두 개 생기지 않게 막는다. */
    @ExceptionHandler(GuestAnalysisAlreadyClaimedException.class)
    public ResponseEntity<ApiResponse<Void>> handleGuestAlreadyClaimed(GuestAnalysisAlreadyClaimedException e) {
        log.info("비회원 분석 재저장 시도: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.fail("GUEST_ANALYSIS_ALREADY_CLAIMED", "This analysis has already been saved."));
    }
}
