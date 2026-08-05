package com.seoulection.user.application.dto.command;

import java.time.Year;

/**
 * 소셜 로그인 유스케이스 입력.
 *
 * <p><b>가입과 로그인이 한 경로다.</b> 구글로 처음 들어온 사람과 이미 계정이 있는 사람을 클라이언트가
 * 구분할 방법이 없기 때문이다 — 구분하려면 "이 이메일이 가입돼 있나"를 묻는 엔드포인트가 필요한데,
 * 그건 <b>계정 열거(account enumeration)</b> 경로를 여는 것이다.
 *
 * @param ageOver14 만 14세 이상 자기신고. <b>신규 가입일 때만 쓰인다</b>(기존 계정은 이미 기록이 있다).
 *                  구글은 나이를 주지 않으므로 우리가 받아야 하고, 동의는 법적 기록이라
 *                  {@code SignUpCommand}와 같은 규칙으로 막는다.
 * @param birthYear 출생연도 자기신고. 마찬가지로 신규 가입일 때만 쓰인다.
 */
public record SocialLoginCommand(String idToken, boolean ageOver14, int birthYear) {

    private static final int EARLIEST_BIRTH_YEAR = 1900;
    private static final int MIN_AGE = 14;

    public SocialLoginCommand {
        if (idToken == null || idToken.isBlank()) {
            throw new IllegalArgumentException("ID 토큰이 필요합니다.");
        }
        // ⚠️ 기존 계정의 로그인에도 이 검증이 걸린다. 그래서 클라이언트는 <b>항상</b> 두 값을 보내야 한다 —
        //    "이미 가입한 사람은 안 보내도 된다"로 두면, 신규인지 아닌지 클라이언트가 알아야 하고
        //    그 판단을 위해 계정 존재를 묻는 경로가 필요해진다.
        if (!ageOver14) {
            throw new IllegalArgumentException("만 14세 이상만 가입할 수 있습니다.");
        }
        int latestAllowed = Year.now().getValue() - MIN_AGE;
        if (birthYear < EARLIEST_BIRTH_YEAR || birthYear > latestAllowed) {
            throw new IllegalArgumentException("출생연도를 올바르게 입력해 주세요.");
        }
    }
}
