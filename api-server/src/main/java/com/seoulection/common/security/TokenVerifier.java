package com.seoulection.common.security;

import com.seoulection.common.UnauthenticatedException;

/**
 * 액세스 토큰 검증 <b>포트</b>. 구현(어댑터)은 infrastructure에 있다.
 *
 * <p><b>왜 {@code common}에 선언하나:</b> 이 포트를 쓰는 것은 {@code common.security}의 필터다.
 * 포트를 {@code user.application}에 두면 common이 user를 import하게 되어, 인증이라는 횡단 관심사가
 * 특정 도메인에 묶인다. 선언은 common이 하고, 구현은 {@code user.infrastructure}가 한다.
 */
public interface TokenVerifier {

    /**
     * 토큰을 검증하고 요청 주체를 복원한다.
     *
     * <p>검증은 <b>서명의 진위 · 만료 여부 · 취소 여부</b>를 모두 포함한다.
     *
     * @throws UnauthenticatedException 세 검사 중 <b>무엇이 실패했든</b> 동일하게 던진다.
     *         실패 사유를 구분해 알려주면 공격자에게 "이 토큰은 서명은 맞는데 만료됐다"는 정보를 준다.
     *         구분은 <b>로그에만</b> 남긴다.
     */
    AuthenticatedUser verify(String token);
}
