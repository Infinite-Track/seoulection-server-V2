package com.seoulection.skin.application.dto.result;

/**
 * 비동기 분석 요청의 응답(202).
 *
 * @param requestId 모델 워커 요청 id — SSE({@code /analysis-requests/{requestId}/events}) 구독 키
 * @param status    모델 분석 상태. 요청 직후는 항상 {@code PENDING}
 * @param report    요청 시점에 끝난 AILabTools 분석 리포트(동기 {@code /analyze} 와 같은 형태). 프론트는 이걸 바로 보여 주고,
 *                  모델 결과는 SSE 로 받는다
 */
public record SkinAnalysisRequestResult(String requestId, String status, SkinAnalysisReportResult report) {
    public static SkinAnalysisRequestResult pending(String requestId, SkinAnalysisReportResult report) {
        return new SkinAnalysisRequestResult(requestId, "PENDING", report);
    }
}
