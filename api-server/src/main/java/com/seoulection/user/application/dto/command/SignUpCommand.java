package com.seoulection.user.application.dto.command;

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
 * @param guestUserId 승격시킬 게스트 행의 PK. {@code null}이면 평범한 신규 가입이다.
 *                  <p>컨트롤러가 {@code Authorization} 헤더의 <b>게스트 토큰</b>에서 뽑아 채운다 —
 *                  요청 본문으로 받지 않는 이유는, 본문으로 받으면 그 토큰을 여기서 다시 검증해야 하고
 *                  그건 필터가 이미 한 일이기 때문이다. 헤더로 오면 <b>검증된 주체</b>가 그대로 넘어온다.
 */
public record SignUpCommand(String email, String password, String nickname, boolean ageOver14,
                            int birthYear, Long guestUserId) {

    /** 사람이 살아 있을 수 있는 가장 이른 출생연도. 오타·손상된 값을 거르기 위한 하한. */
    private static final int EARLIEST_BIRTH_YEAR = 1900;

    /** 만 14세 미만은 가입 불가. 연 나이 기준(월·일을 받지 않으므로 정확한 만 나이는 계산할 수 없다). */
    private static final int MIN_AGE = 14;

    public SignUpCommand {
        // java.md 규약: 입력 검증 실패는 IllegalArgumentException → GlobalExceptionHandler가 400으로 변환.
        if (!ageOver14) {
            throw new IllegalArgumentException("만 14세 이상만 가입할 수 있습니다.");
        }
        // 상한을 상수가 아니라 매번 계산한다 — 하드코딩하면 해가 바뀌는 순간 조용히 틀려진다.
        int latestAllowed = Year.now().getValue() - MIN_AGE;
        if (birthYear < EARLIEST_BIRTH_YEAR || birthYear > latestAllowed) {
            throw new IllegalArgumentException("출생연도를 올바르게 입력해 주세요.");
        }
    }
}
