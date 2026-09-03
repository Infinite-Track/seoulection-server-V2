package com.seoulection.identity.auth.domain.exception;

/**
 * 인증·계정 관련 도메인 예외.
 *
 * <p>{@link com.seoulection.skin.domain.exception.SkinAnalysisException}과 동형 —
 * 실패 "원인"만 {@link Reason}으로 분류해 들고, HTTP 상태코드 같은 웹 관심사는 모른다.
 * Reason → HTTP 상태 매핑은 {@link com.seoulection.common.GlobalExceptionHandler}가 담당한다.
 *
 * <p>{@code message}는 <b>로그용 내부 상세</b>(예: 어떤 이메일인지, 자격증명 중 무엇이 틀렸는지)다.
 * 사용자에게는 {@link Reason#userMessage()}만 노출한다 — 특히 로그인 실패는 이메일/비번 중
 * 무엇이 틀렸는지 사용자에게 구분해 알리지 않는다(계정 열거 공격 방지).
 *
 * <p>세션 자체가 없는 "미인증"은 도메인 무관 횡단 관심사라
 * {@link com.seoulection.common.UnauthenticatedException}가 따로 담당한다(여기 아님).
 */
public class AuthException extends RuntimeException {

    /**
     * 인증/계정 실패 원인. 각 값은 외부 노출용 <b>안정적 에러코드</b>와
     * <b>사용자 안내 메시지</b>를 직접 들고 있다(한글 문자열 하드코딩 분산 방지).
     */
    public enum Reason {
        /** 로그인 실패(이메일 없음 또는 비밀번호 불일치) — 어느 쪽인지 구분해 노출하지 않는다. → 401 */
        INVALID_CREDENTIALS("INVALID_CREDENTIALS",
                "That email or password isn't correct."),
        /** 이미 가입된 이메일로 재가입 시도 — 사전검사 통과 후 동시성으로 뚫린 경우 포함. → 409 */
        DUPLICATE_EMAIL("DUPLICATE_EMAIL",
                "That email is already in use."),
        /**
         * 비밀번호 변경 시 <b>현재 비밀번호</b>가 틀림. → 400 (401이 아니다)
         *
         * <p>이건 인증 실패가 아니다 — 토큰은 멀쩡하고, 요청 <b>본문</b>의 값이 틀린 것이다.
         * 401을 주면 클라이언트가 "로그인이 만료됐다"고 오해해 토큰 갱신을 시도하고,
         * 갱신은 성공하는데 화면은 여전히 안 되는 이상한 상태에 빠진다.
         */
        INVALID_PASSWORD("INVALID_PASSWORD",
                "Your current password isn't correct."),
        /**
         * 소셜 로그인인데 <b>처음 온 계정</b>이고 가입 정보(만 14세 확인·출생연도)가 없음. → 400
         *
         * <p><b>실패가 아니라 "한 단계 더 필요하다"는 신호다.</b> 클라이언트는 이 코드를 받으면
         * 입력 화면을 띄우고 같은 ID 토큰에 두 값을 붙여 다시 부른다.
         *
         * <p>이 코드가 있어야 <b>재방문자에게 출생연도를 다시 묻지 않을 수 있다</b> —
         * 클라이언트는 상대가 신규인지 미리 알 수 없으므로, 서버가 알려주는 수밖에 없다.
         *
         * <p>⚠️ 이것은 "그 구글 계정이 가입돼 있는가"를 알려주는 셈이지만 <b>계정 열거가 되지 않는다</b>:
         * 여기까지 오려면 구글이 <b>그 사용자에게 직접</b> 발급한 ID 토큰이 있어야 한다. 남의 이메일로는
         * 토큰을 만들 수 없으므로, 알아낼 수 있는 것은 "내가 로그인할 수 있는 계정"의 상태뿐이다.
         * (이메일/비밀번호 경로의 열거와 성질이 다르다 — 거기서는 임의 이메일을 마음대로 넣어볼 수 있다.)
         */
        SIGNUP_INFO_REQUIRED("SIGNUP_INFO_REQUIRED",
                "To finish signing up we need your age confirmation (14+) and birth year.");

        private final String code;
        private final String userMessage;

        Reason(String code, String userMessage) {
            this.code = code;
            this.userMessage = userMessage;
        }

        public String code() {
            return code;
        }

        public String userMessage() {
            return userMessage;
        }
    }

    private final Reason reason;

    public AuthException(Reason reason, String internalDetail) {
        super(internalDetail);
        this.reason = reason;
    }

    public AuthException(Reason reason, String internalDetail, Throwable cause) {
        super(internalDetail, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
