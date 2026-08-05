package com.seoulection.user.domain.exception;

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
                "이메일 또는 비밀번호가 올바르지 않습니다."),
        /** 이미 가입된 이메일로 재가입 시도 — 사전검사 통과 후 동시성으로 뚫린 경우 포함. → 409 */
        DUPLICATE_EMAIL("DUPLICATE_EMAIL",
                "이미 사용 중인 이메일입니다."),
        /**
         * 비밀번호 변경 시 <b>현재 비밀번호</b>가 틀림. → 400 (401이 아니다)
         *
         * <p>이건 인증 실패가 아니다 — 토큰은 멀쩡하고, 요청 <b>본문</b>의 값이 틀린 것이다.
         * 401을 주면 클라이언트가 "로그인이 만료됐다"고 오해해 토큰 갱신을 시도하고,
         * 갱신은 성공하는데 화면은 여전히 안 되는 이상한 상태에 빠진다.
         */
        INVALID_PASSWORD("INVALID_PASSWORD",
                "현재 비밀번호가 올바르지 않습니다."),
        /**
         * 이미 정식 계정이 된 행을 <b>옛 게스트 토큰</b>으로 다시 승격하려 함. → 409
         *
         * <p>승격 직후에도 그 게스트 토큰은 만료 전까지 살아 있다. 이걸 거부하지 않으면 방금 만든
         * 계정의 이메일·비밀번호를 덮어쓸 수 있다. 신규 가입으로 조용히 우회시키지도 않는다 —
         * 그러면 게스트 때 만든 설문·리포트가 사라진 걸 사용자가 모른 채 지나간다.
         */
        GUEST_ALREADY_PROMOTED("GUEST_ALREADY_PROMOTED",
                "이미 가입이 완료된 상태입니다. 로그인해 주세요.");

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
