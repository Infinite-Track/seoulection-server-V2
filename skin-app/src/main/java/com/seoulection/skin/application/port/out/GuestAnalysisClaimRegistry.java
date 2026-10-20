package com.seoulection.skin.application.port.out;

import java.time.Instant;

/**
 * 비회원 분석 저장 티켓의 <b>1회 사용</b> 기록.
 *
 * <p>티켓(서명 토큰)은 상태가 없어서 같은 티켓을 두 번 보내면 리포트가 두 개 생긴다. 티켓 id 를 여기 기록해 두 번째부터 거절한다.
 * 기록은 티켓 만료 시각까지만 둔다 — 그 뒤에는 서명 검증이 먼저 막는다.
 */
public interface GuestAnalysisClaimRegistry {

    /**
     * 티켓을 사용 처리한다. 처음이면 {@code true}, 이미 쓰였으면 {@code false}.
     * 판정이 불가능하면(저장소 장애) 예외 — 허용으로 넘기면 장애 중에 중복 저장이 열린다.
     */
    boolean markUsed(String analysisId, Instant expiresAt);
}
