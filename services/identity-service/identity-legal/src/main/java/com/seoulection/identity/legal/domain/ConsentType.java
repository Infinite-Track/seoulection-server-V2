package com.seoulection.identity.legal.domain;

/**
 * 사용자가 명시적으로 확인하거나 동의한 법률 항목.
 *
 * <p>일반 개인정보 수집·이용과 건강 관련 민감정보 처리는 법적 성격이 다르므로
 * 한 값으로 합치지 않는다. 화면에서 한 번에 제출하더라도 DB에는 항목별 행으로 남는다.
 */
public enum ConsentType {
    AGE_OVER_14,
    TERMS_OF_SERVICE,
    PRIVACY_COLLECTION_USE,
    SENSITIVE_INFORMATION_PROCESSING,
    AI_ANALYSIS_DISCLAIMER
}
