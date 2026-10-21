package com.seoulection.notification.adapter.in.kafka;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;

/**
 * {@code skin.analysis.expired.v1} 의 본문 — 발행자는 skin 의 {@code SkinAnalysisExpirationScheduler}
 * (계약 DTO {@code com.seoulection.contract.skin.AnalysisExpiredV1}, event-contracts 0.6.0).
 *
 * <p>모르는 필드는 무시한다 — 계약상 필드 추가는 같은 버전 안에서 일어날 수 있다(계약 README "버전 올리기").
 * 래퍼 타입인 이유: 필드가 빠진 메시지를 0 이 아니라 null 로 받아 {@link #requireSupported()} 에서 거르기 위해서다.
 * ⚠️ 발행자는 {@code userId}·{@code lastReportId} 를 <b>문자열</b>로 보낸다({@code "42"}). userId 는 Jackson 이 Long 으로 바꾼다.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
record SkinAnalysisExpiredMessage(String eventId, String eventType, Integer schemaVersion, Instant occurredAt,
                                  Long userId, String lastReportId, Instant lastAnalyzedAt,
                                  Integer thresholdDays, Integer reminderSequence) {

    /** 🔴 계약 DTO 의 {@code AnalysisExpiredV1.EVENT_TYPE} 과 같아야 한다 — 다르면 모든 메시지가 거부돼 파티션이 멈춘다. */
    static final String EVENT_TYPE = "SKIN_ANALYSIS_EXPIRED";
    static final int SCHEMA_VERSION = 1;

    /** 이 리스너가 처리할 수 있는 메시지인지 확인한다. 아니면 예외 — 건너뛰지 않고 재시도된다(파티션이 멈춘다). */
    SkinAnalysisExpiredMessage requireSupported() {
        if (!EVENT_TYPE.equals(eventType) || schemaVersion == null || schemaVersion != SCHEMA_VERSION) {
            throw new IllegalArgumentException(
                    "처리할 수 없는 피부분석 만료 이벤트: eventType=" + eventType + " schemaVersion=" + schemaVersion + " eventId=" + eventId);
        }
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("피부분석 만료 이벤트에 userId 가 없다: eventId=" + eventId);
        }
        if (lastReportId == null || lastReportId.isBlank() || reminderSequence == null || reminderSequence <= 0
                || thresholdDays == null || thresholdDays <= 0) {
            throw new IllegalArgumentException("피부분석 만료 이벤트의 필수 값이 비었다: eventId=" + eventId);
        }
        return this;
    }
}
