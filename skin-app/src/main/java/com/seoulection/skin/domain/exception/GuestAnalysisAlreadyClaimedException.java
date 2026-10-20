package com.seoulection.skin.domain.exception;

/** 이미 회원 리포트로 저장한 비회원 분석 티켓을 다시 보냈다 → 409 {@code GUEST_ANALYSIS_ALREADY_CLAIMED}. */
public class GuestAnalysisAlreadyClaimedException extends RuntimeException {

    public GuestAnalysisAlreadyClaimedException(String analysisId) {
        super("이미 저장된 비회원 분석이다: analysisId=" + analysisId);
    }
}
