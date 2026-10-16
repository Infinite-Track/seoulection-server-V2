package com.seoulection.skin.application.dto.result;

public record SkinAnalysisRequestResult(String requestId, String status) {
    public static SkinAnalysisRequestResult pending(String requestId) {
        return new SkinAnalysisRequestResult(requestId, "PENDING");
    }
}
