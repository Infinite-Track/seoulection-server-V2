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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * skin-service 가 분석 직전에 부르는 내부 동의 확인 API({@code GET /internal/v1/users/{userId}/consents/skin-analysis}).
 *
 * <p>🔴 "403 이 나오나"만 보지 않는다 — 키가 맞으면 <b>동의 여부가 실제로 true/false 로 갈리는지</b>까지 본다.
 * true 만 늘 나오면 skin 은 동의 없이 유료 분석을 돌린다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class InternalSkinAnalysisConsentIntegrationTest {

    private static final String REQUIRED_FIVE = String.join(",",
            "\"AGE_OVER_14\"", "\"TERMS_OF_SERVICE\"", "\"PRIVACY_COLLECTION_USE\"",
            "\"SENSITIVE_INFORMATION_PROCESSING\"", "\"AI_ANALYSIS_DISCLAIMER\"");

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    /** build.gradle.kts 가 환경변수로 주입한 값(값을 두 곳에 적지 않는다). */
    @Value("${app.service-api-key}")
    String serviceKey;

    private String token;
    private Long userId;

    @BeforeEach
    void signUpAndLogin() throws Exception {
        String email = "skin-consent-%s@b.com".formatted(System.nanoTime());
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"pw123456","nickname":"피부",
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

    @Test
    @DisplayName("★ 필수 동의 전에는 false, 5개 동의 후에는 true — 봉투 없이 필드 하나다")
    void reflectsActualConsent() throws Exception {
        check(userId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allRequiredForSkinAnalysis").value(false))
                .andExpect(jsonPath("$.success").doesNotExist());

        mockMvc.perform(post("/api/v1/users/me/consents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[" + REQUIRED_FIVE + "]}"))
                .andExpect(status().isOk());

        check(userId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allRequiredForSkinAnalysis").value(true));
    }

    @Test
    @DisplayName("선택 동의(알림 수신)만으로는 false")
    void optionalConsentAlone_isFalse() throws Exception {
        mockMvc.perform(post("/api/v1/users/me/consents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[\"NOTIFICATION_RECEIVE\"]}"))
                .andExpect(status().isOk());

        check(userId).andExpect(jsonPath("$.allRequiredForSkinAnalysis").value(false));
    }

    @Test
    @DisplayName("없는 사용자·탈퇴한 사용자는 401 이 아니라 200 false — 호출자가 서비스라 fail-closed 방향으로 답한다")
    void unknownOrWithdrawnUser_isFalse() throws Exception {
        check(Long.MAX_VALUE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allRequiredForSkinAnalysis").value(false));

        mockMvc.perform(post("/api/v1/users/me/consents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[" + REQUIRED_FIVE + "]}"))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());

        check(userId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allRequiredForSkinAnalysis").value(false));
    }

    @Test
    @DisplayName("🔴 서비스 키가 없거나 틀리면 403 ACCESS_DENIED — 동의 여부가 새지 않는다")
    void withoutValidServiceKey_isForbidden() throws Exception {
        mockMvc.perform(get(path(userId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
        mockMvc.perform(get(path(userId)).header("X-Service-Key", "wrong-key"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.allRequiredForSkinAnalysis").doesNotExist());
    }

    @Test
    @DisplayName("🔴 사용자 토큰으로는 열리지 않는다 — 자기 userId 라도 서비스 전용 문이다")
    void userTokenWithoutKey_isForbidden() throws Exception {
        mockMvc.perform(get(path(userId)).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
    }

    private ResultActions check(Long id) throws Exception {
        return mockMvc.perform(get(path(id)).header("X-Service-Key", serviceKey));
    }

    private static String path(Long id) {
        return "/internal/v1/users/" + id + "/consents/skin-analysis";
    }
}
