package com.seoulection.skin.domain.exception;

/**
 * 피부 분석에 필요한 동의가 확인되지 않았다.
 *
 * <p><b>왜 skin 이 자기 예외를 갖나:</b> 동의 기록의 주인은 identity 지만, 그 사실을 <b>분석 흐름의 언어로</b>
 * 번역하는 것은 skin 의 몫이다. identity 의 예외 타입을 그대로 쓰면 skin 이 identity 에 의존하게 되고,
 * 서비스가 분리되면 그 타입 자체가 여기 없다.
 *
 * <p>🔴 <b>"동의 안 함"과 "확인 불가"를 구분한다.</b> 뭉개면 사용자가 이미 한 동의를 계속 다시 하려 든다
 * (contracts/internal-consent.md).
 */
public class ConsentNotSatisfiedException extends RuntimeException {

    /** true = 확인 자체를 못 했다(identity 장애 등). false = 확인했고 동의가 없다. */
    private final boolean unavailable;

    private ConsentNotSatisfiedException(String message, boolean unavailable, Throwable cause) {
        super(message, cause);
        this.unavailable = unavailable;
    }

    public static ConsentNotSatisfiedException missing() {
        return new ConsentNotSatisfiedException("필수 동의 없음", false, null);
    }

    public static ConsentNotSatisfiedException unavailable(Throwable cause) {
        return new ConsentNotSatisfiedException("동의 여부를 확인하지 못했다", true, cause);
    }

    public boolean isUnavailable() {
        return unavailable;
    }
}
