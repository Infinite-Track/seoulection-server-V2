package com.seoulection.identity.legal.adapter.in.web.dto;

/**
 * 내부 API 응답 — skin-service {@code RestConsentGate} 가 읽는다.
 *
 * <p>🔴 필드명 {@code allRequiredForSkinAnalysis} 는 서비스 간 계약이다. 바꾸면 skin 이 값을 못 읽어 피부 분석이 전부 거부된다.
 * 공개 API 의 {@code ConsentStatusResponse} 와 같은 이름을 쓴다(한 개념에 이름 하나).
 */
public record SkinAnalysisConsentResponse(boolean allRequiredForSkinAnalysis) {
}
