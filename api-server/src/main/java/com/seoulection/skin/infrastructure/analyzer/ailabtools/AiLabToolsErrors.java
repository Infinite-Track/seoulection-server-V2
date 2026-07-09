package com.seoulection.skin.infrastructure.analyzer.ailabtools;

import com.seoulection.skin.domain.exception.SkinAnalysisException;
import com.seoulection.skin.domain.exception.SkinAnalysisException.Reason;

/**
 * AILabTools 호출 실패를 우리 도메인의 {@link Reason}으로 번역한다.
 *
 * <p>HTTP/네트워크 의존이 없는 <b>순수 함수</b>들이라 단위 테스트가 쉽다.
 * (실제 RestClient 호출부는 {@link AiLabToolsSkinAnalyzer}가 잡아 이 메서드들로 위임한다.)
 *
 * <p><b>분류 원칙</b>
 * <ul>
 *   <li>HTTP 200 + {@code error_code != 0} → 이미지 "내용" 문제로 본다(요청 자체는 수락됨).
 *       사용자가 다른 사진으로 고칠 수 있으므로 400 계열({@link Reason#NO_FACE}/{@link Reason#BAD_IMAGE}).</li>
 *   <li>HTTP 401/403/429 → 키/쿼터 = 서버 측 문제 → {@link Reason#ANALYZER_AUTH}.</li>
 *   <li>HTTP 5xx·기타 4xx·네트워크 오류 → 일시적 장애 → {@link Reason#ANALYZER_UNAVAILABLE}.</li>
 * </ul>
 *
 * <p>⚠️ error_code 정수값/error_detail 코드 문자열의 정확한 카탈로그는 아직 실 응답으로 확정되지
 * 않았다. 얼굴 관련 여부는 {@code error_detail}의 문자열에 "face"가 포함되는지로 <b>휴리스틱</b>
 * 판별한다. 실제 에러 샘플을 확보하면 정밀화할 것(NO_FACE/BAD_IMAGE는 둘 다 400이라 HTTP 동작은
 * 어긋나도 안전하고, 코드/문구만 달라진다).
 */
final class AiLabToolsErrors {

    private AiLabToolsErrors() {
    }

    /** HTTP 200 본문이 실패를 나타낼 때(error_code != 0 또는 result 누락). */
    static SkinAnalysisException forResponseBody(AiLabToolsResponse body) {
        AiLabToolsResponse.ErrorDetail detail = body == null ? null : body.errorDetail();
        int errorCode = body == null ? -1 : body.errorCode();
        Reason reason = looksFaceRelated(detail) ? Reason.NO_FACE : Reason.BAD_IMAGE;
        return new SkinAnalysisException(reason,
                "AILabTools 본문 실패: error_code=" + errorCode + ", detail=" + describe(detail));
    }

    /** RestClient가 4xx/5xx에서 던진 응답 예외. {@code statusValue}는 HTTP 상태코드. */
    static SkinAnalysisException forHttpStatus(int statusValue, String responseBody, Throwable cause) {
        Reason reason = switch (statusValue) {
            case 401, 403, 429 -> Reason.ANALYZER_AUTH;
            default -> Reason.ANALYZER_UNAVAILABLE;
        };
        return new SkinAnalysisException(reason,
                "AILabTools HTTP " + statusValue + " 응답: " + snippet(responseBody), cause);
    }

    /** 연결 실패 등 HTTP 응답 자체를 받지 못한 경우. */
    static SkinAnalysisException forNetworkFailure(Throwable cause) {
        return new SkinAnalysisException(Reason.ANALYZER_UNAVAILABLE,
                "AILabTools 연결 실패: " + (cause == null ? "unknown" : cause.getMessage()), cause);
    }

    /**
     * HTTP 200을 받았지만 본문을 우리 형식으로 해석하지 못한 경우
     * (비-JSON 본문, 기대한 하위 객체 누락으로 인한 NPE, 미지의 skin_type 코드 등).
     * 사용자 이미지 문제가 아니라 응답 형식/업스트림 이상이므로 일시적 장애로 분류한다.
     */
    static SkinAnalysisException forResponseParseFailure(Throwable cause) {
        return new SkinAnalysisException(Reason.ANALYZER_UNAVAILABLE,
                "AILabTools 응답 해석 실패: " + (cause == null ? "unknown" : cause.getMessage()), cause);
    }

    private static boolean looksFaceRelated(AiLabToolsResponse.ErrorDetail detail) {
        if (detail == null) {
            return false;
        }
        String haystack = (nullToEmpty(detail.code()) + " "
                + nullToEmpty(detail.codeMessage()) + " "
                + nullToEmpty(detail.message())).toLowerCase();
        return haystack.contains("face");
    }

    private static String describe(AiLabToolsResponse.ErrorDetail detail) {
        if (detail == null) {
            return "(none)";
        }
        return "code=" + nullToEmpty(detail.code()) + ", message=" + nullToEmpty(detail.message());
    }

    private static String snippet(String body) {
        if (body == null || body.isBlank()) {
            return "(empty)";
        }
        String trimmed = body.strip();
        return trimmed.length() <= 300 ? trimmed : trimmed.substring(0, 300) + "...";
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
