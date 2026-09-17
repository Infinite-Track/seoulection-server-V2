package com.seoulection.identity.legal;

import com.jayway.jsonpath.JsonPath;
import com.seoulection.identity.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 알림 수신 동의(T098)와 수신 대상 내부 API(T099).
 *
 * <p>진짜 토큰·Postgres·Redis 로 끝까지 태운다 — 인증 경로를 슬라이스로 보면 보호가 안 걸린 채 초록불이 난다(#11).
 * DB 는 마이그레이션이 만든 스키마라서, CHECK 제약에 새 값을 안 넣었으면 여기서 insert 가 거부된다(#26).
 *
 * <p>⚠️ 수신 대상 목록은 컨텍스트를 공유하는 다른 테스트의 사용자도 담는다 — 정확한 목록이 아니라
 * <b>이 테스트가 만든 사용자가 들어 있나/없나</b>만 단언한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class NotificationConsentIntegrationTest {

    /** 피부 분석 필수 5개 — JSON 배열 원소로 넣을 문자열. */
    private static final String REQUIRED_FIVE = String.join(",",
            "\"AGE_OVER_14\"", "\"TERMS_OF_SERVICE\"", "\"PRIVACY_COLLECTION_USE\"",
            "\"SENSITIVE_INFORMATION_PROCESSING\"", "\"AI_ANALYSIS_DISCLAIMER\"");

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper objectMapper;

    /** 내부 API 서비스 키 — build.gradle.kts 가 환경변수로 주입한 값을 그대로 읽는다(값을 두 곳에 적지 않는다). */
    @Value("${app.service-api-key}")
    String serviceKey;

    private String email;
    private String token;
    private Long userId;

    @BeforeEach
    void signUpAndLogin() throws Exception {
        email = "notify-%s@b.com".formatted(System.nanoTime());
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"pw123456","nickname":"알림",
                                 "ageOver14":true,"birthYear":1998} """.formatted(email)))
                .andExpect(status().isOk());

        String body = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"pw123456"} """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        token = JsonPath.read(body, "$.accessToken");
        userId = jdbc.queryForObject("select id from users where email = ?", Long.class, email);
    }

    // ── 동의 → 수신 대상 ─────────────────────────────────────────────

    @Test
    @DisplayName("알림 수신에 동의하면 수신 대상에 들어간다 — 필수 동의 없이 선택 항목만 따로 보낼 수 있다")
    void acceptNotification_aloneIsAllowed_andMakesUserNotifiable() throws Exception {
        accept("\"NOTIFICATION_RECEIVE\"")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notificationReceive").value(true))
                .andExpect(jsonPath("$.allRequiredForSkinAnalysis").value(false));

        assertThat(notifiableUserIds()).contains(userId);
    }

    @Test
    @DisplayName("동의하지 않은 사용자는 수신 대상이 아니다")
    void userWithoutNotificationConsent_isNotNotifiable() throws Exception {
        accept(REQUIRED_FIVE).andExpect(status().isOk());

        assertThat(notifiableUserIds()).doesNotContain(userId);
    }

    @Test
    @DisplayName("철회하면 수신 대상에서 빠지고, 행은 지워지지 않고 철회 시각이 남는다")
    void withdraw_excludesUser_andKeepsTheRecord() throws Exception {
        accept("\"NOTIFICATION_RECEIVE\"").andExpect(status().isOk());

        withdraw("NOTIFICATION_RECEIVE").andExpect(status().isNoContent());

        assertThat(notifiableUserIds()).doesNotContain(userId);
        consentStatus().andExpect(jsonPath("$.notificationReceive").value(false));
        // 동의는 기록이 목적이다(#18) — 행 삭제가 아니라 withdrawn_at 기록이어야 한다.
        Integer withdrawnRows = jdbc.queryForObject("""
                select count(*) from user_consent
                where user_id = ? and consent_type = 'NOTIFICATION_RECEIVE' and withdrawn_at is not null
                """, Integer.class, userId);
        assertThat(withdrawnRows).isEqualTo(1);
    }

    @Test
    @DisplayName("철회 후 재동의하면 다시 수신 대상이 되고, 같은 버전 행이 되살아나 중복 행이 생기지 않는다")
    void reAccept_afterWithdraw_makesUserNotifiableAgain() throws Exception {
        accept("\"NOTIFICATION_RECEIVE\"").andExpect(status().isOk());
        withdraw("NOTIFICATION_RECEIVE").andExpect(status().isNoContent());

        accept("\"NOTIFICATION_RECEIVE\"")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notificationReceive").value(true));

        assertThat(notifiableUserIds()).contains(userId);
        assertThat(notificationRowCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("철회는 멱등이다 — 동의한 적이 없어도, 두 번 철회해도 204")
    void withdraw_isIdempotent() throws Exception {
        withdraw("NOTIFICATION_RECEIVE").andExpect(status().isNoContent());

        accept("\"NOTIFICATION_RECEIVE\"").andExpect(status().isOk());
        withdraw("NOTIFICATION_RECEIVE").andExpect(status().isNoContent());
        withdraw("NOTIFICATION_RECEIVE").andExpect(status().isNoContent());

        assertThat(notifiableUserIds()).doesNotContain(userId);
    }

    @Test
    @DisplayName("탈퇴한 사용자는 동의가 살아 있어도 수신 대상이 아니다")
    void withdrawnMember_isNotNotifiable_evenWithActiveConsent() throws Exception {
        accept("\"NOTIFICATION_RECEIVE\"").andExpect(status().isOk());
        assertThat(notifiableUserIds()).contains(userId);

        mockMvc.perform(delete("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());

        assertThat(notifiableUserIds()).doesNotContain(userId);
    }

    @Test
    @DisplayName("옛 문서 버전의 알림 동의는 세지 않는다 — 화면(현재 버전 기준)과 발송이 어긋나지 않게")
    void oldVersionConsent_isNotNotifiable() throws Exception {
        jdbc.update("""
                insert into user_consent (user_id, consent_type, document_version, accepted_at, withdrawn_at, source)
                values (?, 'NOTIFICATION_RECEIVE', '2000-01-01-v0', now(), null, 'WEB')
                """, userId);

        consentStatus().andExpect(jsonPath("$.notificationReceive").value(false));
        assertThat(notifiableUserIds()).doesNotContain(userId);
    }

    // ── 필수 동의 보호 · 피부 분석 회귀 ───────────────────────────────

    @Test
    @DisplayName("필수 동의는 철회할 수 없다 — 400 CONSENT_NOT_WITHDRAWABLE, 동의는 그대로 살아 있다")
    void requiredConsent_cannotBeWithdrawn() throws Exception {
        accept(REQUIRED_FIVE).andExpect(status().isOk());

        withdraw("TERMS_OF_SERVICE")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("CONSENT_NOT_WITHDRAWABLE"));

        consentStatus()
                .andExpect(jsonPath("$.termsOfService").value(true))
                .andExpect(jsonPath("$.allRequiredForSkinAnalysis").value(true));
    }

    @Test
    @DisplayName("🔴 회귀: 알림 동의 없이도 필수 5개만으로 피부 분석 동의 충족이다 (skin-service 가 이 값으로 판정한다)")
    void skinAnalysisRequirement_doesNotIncludeNotificationConsent() throws Exception {
        accept(REQUIRED_FIVE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notificationReceive").value(false))
                .andExpect(jsonPath("$.allRequiredForSkinAnalysis").value(true));

        // 알림 동의 → 철회를 거쳐도 분석 판정은 흔들리지 않는다.
        accept("\"NOTIFICATION_RECEIVE\"").andExpect(status().isOk());
        withdraw("NOTIFICATION_RECEIVE").andExpect(status().isNoContent());
        consentStatus().andExpect(jsonPath("$.allRequiredForSkinAnalysis").value(true));
    }

    // ── 입력 검증 ───────────────────────────────────────────────────

    @Test
    @DisplayName("items 누락·목록 밖 값·null 원소는 400 INVALID_INPUT (500 으로 새지 않는다)")
    void invalidAcceptRequest_is400() throws Exception {
        for (String body : List.of("{}", "{\"items\":[]}", "{\"items\":[\"FOO\"]}", "{\"items\":[null]}")) {
            mockMvc.perform(post("/api/v1/users/me/consents")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
        }
    }

    @Test
    @DisplayName("목록 밖 type 철회는 400 INVALID_INPUT")
    void withdrawUnknownType_is400() throws Exception {
        withdraw("FOO")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // ── 인증 ───────────────────────────────────────────────────────

    @Test
    @DisplayName("철회는 보호 경로다 — 토큰 없으면 401, 있으면 204 (두 방향 모두 확인, #11)")
    void withdraw_requiresToken() throws Exception {
        mockMvc.perform(delete("/api/v1/users/me/consents/NOTIFICATION_RECEIVE"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").exists());

        withdraw("NOTIFICATION_RECEIVE").andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("수신 대상 내부 API 는 서비스 키로 200 이고(사용자 토큰 불필요), ApiResponse 로 감싸지 않은 id 배열이다")
    void notifiable_isInternal_andReturnsRawArray() throws Exception {
        accept("\"NOTIFICATION_RECEIVE\"").andExpect(status().isOk());

        mockMvc.perform(get("/internal/v1/users/notifiable").header("X-Service-Key", serviceKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.success").doesNotExist());
    }

    @Test
    @DisplayName("🔴 서비스 키가 없거나 틀리면 403 ACCESS_DENIED — 동의한 사용자 목록이 새지 않는다")
    void notifiable_withoutValidServiceKey_isForbidden() throws Exception {
        accept("\"NOTIFICATION_RECEIVE\"").andExpect(status().isOk());

        mockMvc.perform(get("/internal/v1/users/notifiable"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
        mockMvc.perform(get("/internal/v1/users/notifiable").header("X-Service-Key", "wrong-key"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$").isMap()); // 목록(배열)이 아니라 오류 봉투다
    }

    @Test
    @DisplayName("🔴 로그인한 사용자의 토큰으로도 내부 API 는 열리지 않는다 — 서비스 전용 문이다")
    void notifiable_withUserTokenButNoServiceKey_isForbidden() throws Exception {
        mockMvc.perform(get("/internal/v1/users/notifiable")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
    }

    // ── 헬퍼 ───────────────────────────────────────────────────────

    private ResultActions accept(String items) throws Exception {
        return mockMvc.perform(post("/api/v1/users/me/consents")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"items\":[" + items + "]}"));
    }

    private ResultActions withdraw(String type) throws Exception {
        return mockMvc.perform(delete("/api/v1/users/me/consents/" + type)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private ResultActions consentStatus() throws Exception {
        return mockMvc.perform(get("/api/v1/users/me/consents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    private List<Long> notifiableUserIds() throws Exception {
        String body = mockMvc.perform(get("/internal/v1/users/notifiable").header("X-Service-Key", serviceKey))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return List.of(objectMapper.readValue(body, Long[].class));
    }

    private Integer notificationRowCount() {
        return jdbc.queryForObject("""
                select count(*) from user_consent
                where user_id = ? and consent_type = 'NOTIFICATION_RECEIVE'
                """, Integer.class, userId);
    }
}
