package com.seoulection.identity.auth.application.port.out;

/**
 * 소셜 제공자가 발급한 <b>ID 토큰</b>을 검증하는 포트. 구현은 {@code user.infrastructure.token}에 있다.
 *
 * <h2>왜 리다이렉트(authorization code) 플로우가 아닌가</h2>
 * 프론트엔드가 <b>별도 저장소·별도 오리진</b>(Next.js)이고, 이 서버는 세션 없이 자체 JWT만 발급한다.
 * 리다이렉트 플로우를 쓰면 콜백 URL·{@code state} 보관·프론트로 토큰을 되돌려주는 경로가 새로 생기는데,
 * 그 전부가 <b>세션 없는 구조에 억지로 상태를 끼워 넣는 일</b>이다.
 *
 * <p>대신 프론트가 구글에서 ID 토큰을 받아 이 서버로 보내고, 서버는 그 토큰의 서명·발급자·수신자를
 * 검증한 뒤 <b>우리 토큰</b>을 발급한다. 검증에 필요한 것은 구글의 공개키(JWKS)뿐이라
 * 새 의존성이 필요 없다 — 이미 쓰고 있는 Nimbus({@code spring-security-oauth2-jose})로 끝난다.
 * (이 저장소는 전이 의존으로 Jackson 2가 딸려오는 사고를 두 번 겪었다. 의존성을 안 늘리는 것이 이득이다.)
 *
 * <p>⚠️ <b>ID 토큰을 "받았다"는 사실만으로 신뢰하면 안 된다.</b> 서명 검증 없이 payload를 디코드해
 * 이메일만 꺼내 쓰면 누구나 남의 이메일로 로그인할 수 있다 — 구현은 반드시 JWKS 서명 검증과
 * {@code iss}·{@code aud} 확인을 거쳐야 한다.
 */
public interface SocialIdTokenVerifier {

    /**
     * 검증된 소셜 계정 정보.
     *
     * @param provider      제공자 식별자(예: {@code "google"}).
     * @param providerId    제공자 내부의 안정적인 사용자 식별자({@code sub}). <b>이메일과 달리 바뀌지 않는다.</b>
     * @param email         계정 이메일.
     * @param emailVerified 제공자가 이메일 소유를 확인했는가. <b>{@code false}면 기존 계정과 연결하면 안 된다</b> —
     *                      확인되지 않은 이메일로 연결을 허용하면 남의 계정을 가져갈 수 있다.
     * @param name          표시 이름(없을 수 있다).
     */
    record SocialAccount(String provider, String providerId, String email,
                         boolean emailVerified, String name) {
    }

    /**
     * ID 토큰을 검증하고 계정 정보를 꺼낸다.
     *
     * @throws com.seoulection.common.UnauthenticatedException 서명·발급자·수신자·만료 중 하나라도 어긋날 때.
     *         <b>사유는 구분해 알리지 않는다</b>(기존 인증 실패와 같은 규약).
     */
    SocialAccount verify(String idToken);
}
