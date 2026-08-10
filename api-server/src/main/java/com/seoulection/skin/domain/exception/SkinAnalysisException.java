package com.seoulection.skin.domain.exception;

/**
 * 피부 분석이 실패했음을 알리는 도메인 예외.
 *
 * <p>실패 "원인"만 {@link Reason}으로 분류해 들고 있고, HTTP 상태코드 같은 웹 관심사는
 * 일부러 모른다 — 웹 타입을 도메인으로 끌고 들어가지 않기 위함. Reason → HTTP 상태 매핑은
 * {@link com.seoulection.common.GlobalExceptionHandler}가 담당한다.
 *
 * <p>예외의 {@code message}는 <b>로그용 내부 상세</b>다(예: AILabTools error_code/응답 코드).
 * 사용자에게 보여줄 안내 문구는 {@link Reason#userMessage()}이며, 핸들러가 그것만 노출한다.
 */
public class SkinAnalysisException extends RuntimeException {

    /**
     * 분석 실패의 원인 분류. 각 값은 외부에 노출할 <b>안정적 에러코드</b>와
     * <b>사용자 안내 메시지</b>를 직접 들고 있다(한글 문자열 하드코딩 분산 방지).
     *
     * <p>{@link #ANALYZER_AUTH}와 {@link #ANALYZER_UNAVAILABLE}는 원인은 다르지만(키/쿼터 vs 장애)
     * 둘 다 "우리 쪽 문제"라 사용자에겐 동일한 코드/문구로 보인다. 구분은 로그를 위한 것.
     */
    public enum Reason {
        /** 사진에서 얼굴을 찾지 못함 — 사용자가 다른 사진으로 고칠 수 있음. */
        NO_FACE("NO_FACE_DETECTED",
                "Please upload a selfie where your face is clearly visible — facing forward, well lit, nothing covering it."),
        /** 얼굴 외 이미지 품질/형식 문제 — 역시 사용자가 고칠 수 있음. */
        BAD_IMAGE("INVALID_IMAGE",
                "We can't analyze this image. Please try a different photo."),
        /** 분석 API 인증/쿼터 문제 — 서버 측 문제. 상세는 숨긴다. */
        ANALYZER_AUTH("ANALYZER_UNAVAILABLE",
                "The analysis service is temporarily unavailable. Please try again shortly."),
        /** 분석 API 장애/네트워크 오류 — 일시적, 재시도 가치 있음. */
        ANALYZER_UNAVAILABLE("ANALYZER_UNAVAILABLE",
                "The analysis service is unstable right now. Please try again shortly.");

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

    public SkinAnalysisException(Reason reason, String internalDetail) {
        super(internalDetail);
        this.reason = reason;
    }

    public SkinAnalysisException(Reason reason, String internalDetail, Throwable cause) {
        super(internalDetail, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
