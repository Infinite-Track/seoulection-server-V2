package com.seoulection.identity.auth.application.dto.command;

import java.time.Year;

/**
 * 회원가입 유스케이스 입력 — application이 소유. 컨트롤러가 presentation의 요청 DTO를 이걸로 번역해
 * 넘긴다(application이 presentation 타입에 의존하지 않도록).
 *
 * @param ageOver14 만 14세 이상 자기신고. 컨트롤러의 {@code @AssertTrue}가 이미 걸러내지만,
 *                  여기서 한 번 더 막는다 — <b>가입 경로가 HTTP 하나뿐이라는 보장이 없기 때문이다</b>
 *                  (시드 러너·관리자 앱 등이 이 커맨드를 직접 만들 수 있다). 동의는 법적 기록이라
 *                  "어느 경로로도 동의 없이 기록이 생기지 않는다"를 타입 수준에서 지킨다.
 * @param birthYear 출생연도 자기신고(연령대 통계용). {@code ageOver14}와 <b>목적이 다르다</b> —
 *                  체크박스는 "동의를 받았다"는 법적 기록이고 이쪽은 분석 데이터다. 둘 다 자기신고라
 *                  본인인증으로 검증하지는 않지만, <b>서로 모순되는 값은 거부한다</b>
 *                  (14세 미만인 출생연도로 "만 14세 이상"에 동의할 수는 없다).
 */
public record SignUpCommand(String email, String password, String nickname, boolean ageOver14,
                            int birthYear) {

    /** 사람이 살아 있을 수 있는 가장 이른 출생연도. 오타·손상된 값을 거르기 위한 하한. */
    private static final int EARLIEST_BIRTH_YEAR = 1900;

    /** 만 14세 미만은 가입 불가. 연 나이 기준(월·일을 받지 않으므로 정확한 만 나이는 계산할 수 없다). */
    private static final int MIN_AGE = 14;

    public SignUpCommand {
        // java.md 규약: 입력 검증 실패는 IllegalArgumentException → GlobalExceptionHandler가 400으로 변환.
        if (!ageOver14) {
            throw new IllegalArgumentException("You must be 14 or older to sign up.");
        }
        // 상한을 상수가 아니라 매번 계산한다 — 하드코딩하면 해가 바뀌는 순간 조용히 틀려진다.
        int latestAllowed = Year.now().getValue() - MIN_AGE;
        if (birthYear < EARLIEST_BIRTH_YEAR || birthYear > latestAllowed) {
            throw new IllegalArgumentException("Please enter a valid birth year.");
        }
    }
}
