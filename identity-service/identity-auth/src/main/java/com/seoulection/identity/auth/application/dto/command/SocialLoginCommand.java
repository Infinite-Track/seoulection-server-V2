package com.seoulection.identity.auth.application.dto.command;

import java.time.Year;

/**
 * 소셜 로그인 유스케이스 입력.
 *
 * <p><b>가입과 로그인이 한 경로다.</b> 구글로 처음 들어온 사람과 이미 계정이 있는 사람을 클라이언트가
 * 구분할 방법이 없기 때문이다 — 구분하려면 "이 이메일이 가입돼 있나"를 묻는 엔드포인트가 필요한데,
 * 그건 <b>계정 열거(account enumeration)</b> 경로를 여는 것이다.
 *
 * <p><b>가입 정보 두 개는 선택값이다</b>(2026-08-10 변경). 예전에는 필수였는데, 그러면 클라이언트가
 * 신규인지 알 수 없으므로 <b>재방문자에게도 매번 출생연도를 물어야</b> 했다. 지금은 없이 부르면
 * 서버가 {@code SIGNUP_INFO_REQUIRED}로 "한 단계 더 필요하다"고 알려준다
 * (근거·열거 안전성은 {@link com.seoulection.user.domain.exception.AuthException.Reason#SIGNUP_INFO_REQUIRED}).
 *
 * <p>🔴 <b>래퍼 타입이어야 한다.</b> primitive({@code boolean}/{@code int})로 두면 컨트롤러가 넘기는
 * {@code Boolean}/{@code Integer} null이 언박싱되며 <b>NPE → 500</b>이 된다. 선택값으로 바꾸는 순간
 * 이 둘은 한 묶음이다.
 *
 * @param ageOver14 만 14세 이상 자기신고. <b>신규 가입일 때만 쓰인다</b>(기존 계정은 이미 기록이 있다).
 *                  구글은 나이를 주지 않으므로 우리가 받아야 하고, 동의는 법적 기록이라
 *                  {@code SignUpCommand}와 같은 규칙으로 막는다. null = "아직 안 물어봤다".
 * @param birthYear 출생연도 자기신고. 마찬가지로 신규 가입일 때만 쓰인다. null = "아직 안 물어봤다".
 */
public record SocialLoginCommand(String idToken, Boolean ageOver14, Integer birthYear) {

    private static final int EARLIEST_BIRTH_YEAR = 1900;
    private static final int MIN_AGE = 14;

    public SocialLoginCommand {
        if (idToken == null || idToken.isBlank()) {
            throw new IllegalArgumentException("An ID token is required.");
        }
        // ⚠️ null은 통과시킨다 — "안 보냄"은 오류가 아니라 재방문자의 정상 경로다.
        //    보냈는데 값이 틀린 경우만 여기서 막는다("거부함"과 "안 보냄"의 구분).
        if (ageOver14 != null && !ageOver14) {
            throw new IllegalArgumentException("You must be 14 or older to sign up.");
        }
        if (birthYear != null) {
            int latestAllowed = Year.now().getValue() - MIN_AGE;
            if (birthYear < EARLIEST_BIRTH_YEAR || birthYear > latestAllowed) {
                throw new IllegalArgumentException("Please enter a valid birth year.");
            }
        }
    }

    /** 신규 가입을 진행하기에 충분한가. 둘 중 하나만 와도 부족하다(동의 기록과 나이가 짝이다). */
    public boolean hasSignUpInfo() {
        return ageOver14 != null && birthYear != null;
    }
}
