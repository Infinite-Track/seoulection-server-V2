package com.seoulection.identity.auth.application.port.out;

/**
 * 탈퇴 시 애플 쪽 연결을 끊는 포트(App Store 심사 요건 — 계정 삭제 시 Sign in with Apple 토큰 폐기).
 *
 * <p>애플 토큰은 저장하지 않는다. 탈퇴 시점에 클라이언트가 애플 재인증으로 받은 <b>새 authorization code</b>를
 * 교환해 refresh token 을 얻고, 그걸 바로 폐기한다.
 */
public interface AppleAccountRevoker {

    /**
     * @param authorizationCode 탈퇴 직전 애플 재인증으로 받은 코드. 비었으면 {@link IllegalArgumentException}(400).
     * @param expectedSubject   이 계정에 연결된 애플 {@code sub}. 교환 결과가 다른 애플 계정이면 거부한다.
     */
    void revoke(String authorizationCode, String expectedSubject);
}
