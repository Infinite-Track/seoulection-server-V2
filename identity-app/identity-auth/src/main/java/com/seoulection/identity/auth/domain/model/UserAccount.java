package com.seoulection.identity.auth.domain.model;

/**
 * auth 가 보는 사용자 — <b>로그인·토큰 발급에 필요한 만큼만</b> 담는다.
 *
 * <p>사용자 데이터의 주인은 identity-core 의 {@code User} 다. auth 는 그 타입을 import 하지 않고
 * {@link com.seoulection.identity.auth.application.port.out.UserAccountPort} 로 이 모양만 받는다 —
 * core 가 auth 를 조립하므로 auth 가 core 를 알면 순환이다.
 *
 * @param passwordHash 이미 해시된 값. 소셜 전용 계정은 아무도 평문을 모르는 해시다.
 * @param appleSubject 애플 계정의 {@code sub}. {@code null} 이면 애플로 만든 계정이 아니다.
 */
public record UserAccount(Long id, String email, String passwordHash, String nickname, Integer birthYear,
                          String appleSubject) {

    public boolean isAppleAccount() {
        return appleSubject != null;
    }
}
