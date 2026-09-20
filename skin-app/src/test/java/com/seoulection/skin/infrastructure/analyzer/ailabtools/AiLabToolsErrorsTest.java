package com.seoulection.skin.infrastructure.analyzer.ailabtools;

import com.seoulection.skin.domain.exception.SkinAnalysisException;
import com.seoulection.skin.domain.exception.SkinAnalysisException.Reason;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * AILabTools 실패 → {@link Reason} 번역 규칙을 HTTP 없이 순수 검증한다.
 */
class AiLabToolsErrorsTest {

    private static AiLabToolsResponse body(int errorCode, String code, String message) {
        AiLabToolsResponse.ErrorDetail detail =
                new AiLabToolsResponse.ErrorDetail(0, code, code, message);
        return new AiLabToolsResponse(errorCode, detail, null);
    }

    @Test
    @DisplayName("본문 에러가 face 관련이면 NO_FACE")
    void bodyFaceError() {
        var ex = AiLabToolsErrors.forResponseBody(body(1001, "NO_FACE_DETECTED", "no face found"));
        assertEquals(Reason.NO_FACE, ex.reason());
    }

    @Test
    @DisplayName("본문 에러가 face 무관이면 BAD_IMAGE")
    void bodyOtherError() {
        var ex = AiLabToolsErrors.forResponseBody(body(2001, "IMAGE_TOO_SMALL", "image resolution too low"));
        assertEquals(Reason.BAD_IMAGE, ex.reason());
    }

    @Test
    @DisplayName("error_detail 가 없어도 안전하게 BAD_IMAGE")
    void bodyErrorWithoutDetail() {
        var ex = AiLabToolsErrors.forResponseBody(new AiLabToolsResponse(3001, null, null));
        assertEquals(Reason.BAD_IMAGE, ex.reason());
    }

    @Test
    @DisplayName("401/403/429 는 인증/쿼터 → ANALYZER_AUTH")
    void httpAuthErrors() {
        assertEquals(Reason.ANALYZER_AUTH, AiLabToolsErrors.forHttpStatus(401, "{}", null).reason());
        assertEquals(Reason.ANALYZER_AUTH, AiLabToolsErrors.forHttpStatus(403, "{}", null).reason());
        assertEquals(Reason.ANALYZER_AUTH, AiLabToolsErrors.forHttpStatus(429, "{}", null).reason());
    }

    @Test
    @DisplayName("5xx·기타 4xx 는 일시적 장애 → ANALYZER_UNAVAILABLE")
    void httpServerErrors() {
        assertEquals(Reason.ANALYZER_UNAVAILABLE, AiLabToolsErrors.forHttpStatus(500, "boom", null).reason());
        assertEquals(Reason.ANALYZER_UNAVAILABLE, AiLabToolsErrors.forHttpStatus(503, "", null).reason());
        assertEquals(Reason.ANALYZER_UNAVAILABLE, AiLabToolsErrors.forHttpStatus(404, "{}", null).reason());
    }

    /**
     * 실 응답(2026-07-19). 얼굴 미검출은 HTTP 200 본문이 아니라 422로 온다.
     * 이걸 ANALYZER_UNAVAILABLE(503)로 두면 "서비스 불안정"이라 안내되어
     * 사용자가 같은 사진으로 재시도만 반복하게 된다.
     */
    @Test
    @DisplayName("422 + face 문구 → NO_FACE (사용자가 고칠 수 있음)")
    void http422FaceUnrecognizable() {
        String realBody = """
                {"error_code":422,"error_code_str":"FILE_CONTENT_NON_COMPLIANCE",\
                "error_detail":{"code":"ERROR_FACE_UNRECOGNIZABLE","message":"INVALID_IMAGE_FACE",\
                "status_code":422,"code_message":"Unable to recognize face."},\
                "error_msg":"File content does not meet requirements. - INVALID_IMAGE_FACE"}""";
        assertEquals(Reason.NO_FACE, AiLabToolsErrors.forHttpStatus(422, realBody, null).reason());
    }

    @Test
    @DisplayName("400 형식 거절(face 무관) → BAD_IMAGE")
    void http400UnsupportedFormat() {
        String realBody = """
                {"error_code":400,"error_code_str":"UNSUPPORTED_PARAMETER_VALUES",\
                "error_msg":"Invalid parameter values. - image: Only JPEG, JPG are supported."}""";
        assertEquals(Reason.BAD_IMAGE, AiLabToolsErrors.forHttpStatus(400, realBody, null).reason());
    }

    @Test
    @DisplayName("본문이 null 이어도 터지지 않고 BAD_IMAGE")
    void httpContentErrorWithNullBody() {
        assertEquals(Reason.BAD_IMAGE, AiLabToolsErrors.forHttpStatus(422, null, null).reason());
    }

    @Test
    @DisplayName("네트워크 실패는 ANALYZER_UNAVAILABLE")
    void networkFailure() {
        var ex = AiLabToolsErrors.forNetworkFailure(new RuntimeException("connection refused"));
        assertEquals(Reason.ANALYZER_UNAVAILABLE, ex.reason());
    }

    @Test
    @DisplayName("200 본문 해석 실패(비-JSON/누락 필드/미지 코드)는 ANALYZER_UNAVAILABLE")
    void responseParseFailure() {
        var ex = AiLabToolsErrors.forResponseParseFailure(new RuntimeException("Unexpected end-of-input"));
        assertEquals(Reason.ANALYZER_UNAVAILABLE, ex.reason());
    }

    @Test
    @DisplayName("인증 실패의 외부 노출 코드는 ANALYZER_UNAVAILABLE 로 숨겨진다")
    void authReasonHidesAsUnavailableCode() {
        SkinAnalysisException ex = AiLabToolsErrors.forHttpStatus(401, "bad key", null);
        assertEquals("ANALYZER_UNAVAILABLE", ex.reason().code());
    }
}
