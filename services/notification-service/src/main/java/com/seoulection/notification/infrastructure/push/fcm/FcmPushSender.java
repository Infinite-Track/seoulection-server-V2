package com.seoulection.notification.infrastructure.push.fcm;

import com.seoulection.notification.application.port.PushSender;
import com.seoulection.notification.domain.entity.DeviceRegistration;
import com.seoulection.notification.domain.entity.Notification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * FCM HTTP v1 API 로 발송한다.
 * 원문: {@code https://firebase.google.com/docs/reference/fcm/rest/v1/projects.messages/send}
 *
 * <p>🔴 <b>기기 해제(TOKEN_INVALID)는 {@code errorCode} 로만 판정한다 — 상태코드로 판정하지 말 것.</b>
 * <ul>
 *   <li>{@code INVALID_ARGUMENT}(400)는 "토큰이 틀렸다"와 "우리 페이로드가 틀렸다"를 구분하지 않는다.
 *       해제로 매핑하면 <b>페이로드 버그 한 번에 전 사용자의 기기가 해제된다.</b></li>
 *   <li>{@code THIRD_PARTY_AUTH_ERROR}(401)는 APNs 키 설정 문제다. 해제로 매핑하면 iOS 전체가 날아간다.</li>
 *   <li>{@code project_id} 가 틀려도 404 가 온다(errorCode 없이). 404 만 보고 해제하면 역시 전부 날아간다.</li>
 * </ul>
 * 해제는 되돌릴 수 없고(앱이 다시 등록할 때까지 발송 불가) 잘못 남겨 두는 비용은 실패 로그뿐이라, 애매하면 남긴다.
 *
 * <p>🔴 {@link PushSender} 계약대로 <b>예외를 던지지 않는다.</b> 모든 실패는 {@link Result} 로 돌려준다.
 *
 * <p>⚠️ 로그에 기기 토큰을 찍지 않는다 — 토큰을 알면 그 기기를 자기 계정에 등록할 수 있다(tasks T133).
 * 등록 id 로 추적한다.
 */
public class FcmPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(FcmPushSender.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    /** 이 둘만 "그 기기 토큰은 죽었다"는 뜻이다. */
    private static final Set<String> DEAD_TOKEN_CODES = Set.of("UNREGISTERED", "SENDER_ID_MISMATCH");
    private static final String FCM_ERROR_TYPE = "type.googleapis.com/google.firebase.fcm.v1.FcmError";

    private final RestClient restClient;
    private final GoogleAccessTokenProvider tokens;
    private final String sendUri;

    FcmPushSender(RestClient restClient, GoogleAccessTokenProvider tokens, String apiBaseUrl, String projectId) {
        this.restClient = restClient;
        this.tokens = tokens;
        this.sendUri = apiBaseUrl + "/v1/projects/" + projectId + "/messages:send";
    }

    @Override
    public Result send(DeviceRegistration device, Notification notification) {
        try {
            return sendWithAuthRetry(device, notification);
        } catch (RuntimeException e) {
            // 토큰 서버 장애·타임아웃·연결 거부 등. 등록은 살려둔다.
            log.warn("FCM 발송 실패(일시적) — registrationId={}, notificationId={}: {}",
                    device.id(), notification.id(), e.toString());
            return Result.TEMPORARY_FAILURE;
        }
    }

    /** 우리 액세스 토큰이 거절되면(401, errorCode 없음) 한 번만 재발급해 다시 보낸다. */
    private Result sendWithAuthRetry(DeviceRegistration device, Notification notification) {
        String accessToken = tokens.token();
        try {
            post(accessToken, device, notification);
            return Result.DELIVERED;
        } catch (RestClientResponseException e) {
            FcmError error = FcmError.parse(e.getResponseBodyAsString());
            if (e.getStatusCode().value() == 401 && error.errorCode() == null) {
                tokens.invalidate(accessToken);
                try {
                    post(tokens.token(), device, notification);
                    return Result.DELIVERED;
                } catch (RestClientResponseException retried) {
                    return classify(retried.getStatusCode().value(),
                            FcmError.parse(retried.getResponseBodyAsString()), device, notification);
                }
            }
            return classify(e.getStatusCode().value(), error, device, notification);
        }
    }

    private void post(String accessToken, DeviceRegistration device, Notification notification) {
        restClient.post()
                .uri(sendUri)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new SendRequest(Message.of(device, notification)))
                .retrieve()
                .toBodilessEntity();
    }

    private Result classify(int status, FcmError error, DeviceRegistration device, Notification notification) {
        if (error.errorCode() != null && DEAD_TOKEN_CODES.contains(error.errorCode())) {
            log.info("FCM 기기 토큰 무효({}) — 등록을 해제한다. registrationId={}",
                    error.errorCode(), device.id());
            return Result.TOKEN_INVALID;
        }
        // INVALID_ARGUMENT·THIRD_PARTY_AUTH_ERROR·errorCode 없는 4xx 는 사람이 봐야 하는 설정/코드 문제다.
        // 재시도해도 안 낫지만 기기 탓이 아닐 수 있으므로 해제하지 않는다(클래스 주석).
        boolean needsHuman = status < 500 && status != 429;
        String message = "FCM 발송 거절 — status={}, errorCode={}, registrationId={}, notificationId={}, message={}";
        if (needsHuman) {
            log.error(message, status, error.errorCode(), device.id(), notification.id(), error.message());
        } else {
            log.warn(message, status, error.errorCode(), device.id(), notification.id(), error.message());
        }
        return Result.TEMPORARY_FAILURE;
    }

    // ── 요청 본문 ────────────────────────────────────────────────────────────────

    record SendRequest(Message message) {
    }

    /**
     * @param data 앱이 알림을 눌렀을 때 이동할 곳을 정하는 값. 🔴 FCM 규칙상 <b>값은 전부 문자열</b>이고 null 을 넣을 수 없다.
     */
    record Message(String token, Content notification, Map<String, String> data) {

        static Message of(DeviceRegistration device, Notification notification) {
            Map<String, String> data = new LinkedHashMap<>();
            putIfPresent(data, "notificationId", notification.id());
            putIfPresent(data, "type", notification.type());
            putIfPresent(data, "targetType", notification.targetType());
            putIfPresent(data, "targetId", notification.targetId());
            return new Message(device.deviceToken(),
                    new Content(notification.title(), notification.body()),
                    Map.copyOf(data));
        }

        private static void putIfPresent(Map<String, String> data, String key, Object value) {
            if (value != null) {
                data.put(key, value.toString());
            }
        }
    }

    record Content(String title, String body) {
    }

    // ── 오류 본문 ────────────────────────────────────────────────────────────────

    /**
     * FCM 오류 본문에서 판정에 쓰는 값만 꺼낸다.
     *
     * <p>⚠️ 본문이 JSON 이 아닐 수 있다(앞단 프록시의 HTML 502 등). 그때 파싱 예외를 던지면
     * 분류 자체가 무너지므로(#17) 빈 값으로 돌려준다 → 일시적 실패로 떨어진다.
     *
     * @param errorCode {@code details[]} 중 {@code FcmError} 타입의 {@code errorCode}. 없으면 null.
     */
    record FcmError(String errorCode, String message) {

        static FcmError parse(String body) {
            if (body == null || body.isBlank()) {
                return new FcmError(null, null);
            }
            try {
                JsonNode error = JSON.readTree(body).path("error");
                String errorCode = null;
                for (JsonNode detail : error.path("details")) {
                    if (FCM_ERROR_TYPE.equals(detail.path("@type").asString(null))) {
                        errorCode = detail.path("errorCode").asString(null);
                    }
                }
                return new FcmError(errorCode, error.path("message").asString(null));
            } catch (JacksonException e) {
                return new FcmError(null, null);
            }
        }
    }
}
