package com.seoulection.identity.legal.domain.model;

/**
 * 사용자가 명시적으로 확인하거나 동의한 법률 항목.
 *
 * <p>일반 개인정보 수집·이용과 건강 관련 민감정보 처리는 법적 성격이 다르므로
 * 한 값으로 합치지 않는다. 화면에서 한 번에 제출하더라도 DB에는 항목별 행으로 남는다.
 *
 * <p>🔴 <b>값을 추가하면 DB 의 {@code ck_user_consent_type} CHECK 제약도 같이 바꿔야 한다</b>
 * (api-server Flyway 가 스키마 주인 — likely-mistakes #16c·#24). 안 바꾸면 그 값의 저장이 DB 에서 거부된다.
 * 테스트용 identity 마이그레이션에도 같은 제약이 있으니 둘 다 맞출 것.
 *
 * <p>⚠️ "어느 기능에 어떤 동의가 필수인가"는 여기서 파생하지 않는다 — 기능마다 다르다
 * ({@code ConsentPolicy.SKIN_ANALYSIS_REQUIRED} 는 명시 목록이다). 여기 두는 것은 항목 자체의 성질뿐이다.
 */
public enum ConsentType {
    AGE_OVER_14(false),
    TERMS_OF_SERVICE(false),
    PRIVACY_COLLECTION_USE(false),
    SENSITIVE_INFORMATION_PROCESSING(false),
    AI_ANALYSIS_DISCLAIMER(false),
    /** 알림(푸시) 수신 동의 — 선택 항목이며 언제든 철회할 수 있다(명세 FR-022a·A-15). */
    NOTIFICATION_RECEIVE(true);

    private final boolean withdrawable;

    ConsentType(boolean withdrawable) {
        this.withdrawable = withdrawable;
    }

    /**
     * 사용자가 이 항목만 따로 철회할 수 있는가.
     *
     * <p>서비스 이용의 전제가 되는 항목(약관·개인정보 등)은 개별 철회를 받지 않는다 —
     * 그 경우 사용자가 할 일은 회원 탈퇴다. 선택 항목만 철회할 수 있다.
     */
    public boolean withdrawable() {
        return withdrawable;
    }
}
