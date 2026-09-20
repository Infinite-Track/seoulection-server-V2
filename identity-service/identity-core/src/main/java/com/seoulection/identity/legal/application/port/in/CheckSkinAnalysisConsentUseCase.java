package com.seoulection.identity.legal.application.port.in;

/**
 * 이 사용자가 피부 분석에 필요한 동의를 (현재 문서 버전으로) 모두 마쳤는가.
 * skin-service 가 분석 직전에 내부 API 로 묻는다(contracts/internal-consent.md).
 *
 * <p>⚠️ <b>없는 사용자(탈퇴 포함)는 {@code false}</b> 다 — 예외를 던지지 않는다. 호출자는 사용자 요청이 아니라
 * 서비스이므로 401 은 의미가 없고, false 면 skin 이 "동의 필요"로 거절한다(fail-closed 방향).
 */
public interface CheckSkinAnalysisConsentUseCase {

    boolean allRequiredForSkinAnalysis(Long userId);
}
