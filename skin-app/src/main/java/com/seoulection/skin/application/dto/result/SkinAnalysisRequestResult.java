package com.seoulection.skin.application.dto.result;

/**
 * 비동기 분석 요청의 상태 — 202 응답과 SSE({@code /analysis-requests/{requestId}/events}) 본문이 같은 형태다.
 *
 * @param requestId     모델 워커 요청 id — SSE 구독 키
 * @param status        {@code PENDING} / {@code SUCCEEDED} / {@code FAILED}
 * @param failureReason 실패 코드(NO_FACE·LOW_QUALITY·MODEL_ERROR). 실패가 아니면 {@code null}
 * @param report        완료된 리포트(동기 {@code /analyze} 와 같은 형태). 대기 중·실패면 {@code null}
 */
public record SkinAnalysisRequestResult(String requestId, String status, String failureReason,
                                        SkinAnalysisReportResult report) {

    public static SkinAnalysisRequestResult pending(String requestId) {
        return new SkinAnalysisRequestResult(requestId, "PENDING", null, null);
    }

    public static SkinAnalysisRequestResult failed(String requestId, String failureReason) {
        return new SkinAnalysisRequestResult(requestId, "FAILED", failureReason, null);
    }

    public static SkinAnalysisRequestResult succeeded(String requestId, SkinAnalysisReportResult report) {
        return new SkinAnalysisRequestResult(requestId, "SUCCEEDED", null, report);
    }
}
