package com.seoulection.identity.auth.application.port.out;

/**
 * 애플 ID 토큰 검증 포트. 구현은 {@code adapter.out.token.AppleIdTokenVerifier}.
 *
 * <p>⚠️ {@link SocialIdTokenVerifier} 를 상속하지 않는 <b>별도 포트</b>다. 같은 타입으로 두면 구글·애플 구현이
 * 둘 다 그 타입의 빈이 되어 {@code AuthService} 주입이 모호해진다(그리고 구글 테스트의 {@code @MockitoBean} 이
 * 애플 구현까지 덮는다). 결과 모양만 {@link SocialIdTokenVerifier.SocialAccount} 로 공유한다.
 */
public interface AppleIdentityVerifier {

    /**
     * @throws com.seoulection.configuration.security.UnauthenticatedException 서명·발급자·수신자·만료 중 하나라도 어긋날 때
     */
    SocialIdTokenVerifier.SocialAccount verify(String idToken);
}
