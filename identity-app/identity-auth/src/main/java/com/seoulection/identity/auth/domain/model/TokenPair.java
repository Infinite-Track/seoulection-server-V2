package com.seoulection.identity.auth.domain.model;

/**
 * 로그인·갱신의 결과물 — <b>순수 도메인 값</b>(기술 무의존).
 *
 * <p><b>불변식:</b> 둘 다 항상 존재한다. 부분 발급(액세스만, 리프레시만)은 없다 —
 * 발급이 실패하면 예외를 던지지 {@code null}을 담지 않는다.
 */
public record TokenPair(IssuedToken accessToken, IssuedToken refreshToken) {

    public TokenPair {
        if (accessToken == null || refreshToken == null) {
            throw new IllegalStateException("토큰 쌍은 부분 발급될 수 없습니다.");
        }
    }
}
