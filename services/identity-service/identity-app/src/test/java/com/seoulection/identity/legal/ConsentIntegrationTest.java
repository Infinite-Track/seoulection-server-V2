package com.seoulection.identity.legal;

import com.jayway.jsonpath.JsonPath;
import com.seoulection.identity.TestcontainersConfiguration;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ConsentIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    @DisplayName("일반 개인정보와 민감정보 동의는 별도 행이고 같은 버전 재동의는 중복되지 않는다")
    void consentItems_arePersistedSeparatelyAndIdempotently() throws Exception {
        String token = signUpAndLogin();

        acceptAll(token);
        acceptAll(token);

        Integer count = jdbc.queryForObject("""
                select count(*) from user_consent
                where user_id = (select id from users where email = ?)
                """, Integer.class, emailForToken);
        assertThat(count).isEqualTo(5);

        Integer privacyCount = consentTypeCount("PRIVACY_COLLECTION_USE");
        Integer sensitiveCount = consentTypeCount("SENSITIVE_INFORMATION_PROCESSING");
        assertThat(privacyCount).isEqualTo(1);
        assertThat(sensitiveCount).isEqualTo(1);
    }

    @Test
    @Disabled("👥 skin-service 담당자에게 인계 — POST /api/v1/skin/analyze 를 부르는데 그 엔드포인트는 identity 에 없다. 동의가 없으면 분석이 거부되는가는 이제 **서비스 경계를 넘는 검증**이다(contracts/internal-consent.md). skin 분리 후 그쪽에서 ConsentGate 를 통해 확인하거나, e2e 로 올릴 것.")
    @DisplayName("일반 개인정보 동의만으로는 민감한 피부 분석을 호출할 수 없다")
    void generalPrivacyConsent_doesNotSubstituteForSensitiveConsent() throws Exception {
        String token = signUpAndLogin();

        mockMvc.perform(post("/api/v1/users/me/consents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":["AGE_OVER_14","TERMS_OF_SERVICE","PRIVACY_COLLECTION_USE"]} """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.privacyCollectionUse").value(true))
                .andExpect(jsonPath("$.sensitiveInformationProcessing").value(false))
                .andExpect(jsonPath("$.allRequiredForSkinAnalysis").value(false));

        MockMultipartFile image = new MockMultipartFile(
                "image", "selfie.jpg", MediaType.IMAGE_JPEG_VALUE, "fake".getBytes());
        mockMvc.perform(multipart("/api/v1/skin/analyze").file(image)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("CONSENT_REQUIRED"));
    }

    private String emailForToken;

    private String signUpAndLogin() throws Exception {
        emailForToken = "consent-%s@b.com".formatted(System.nanoTime());
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"pw123456","nickname":"동의",
                                 "ageOver14":true,"birthYear":1998} """.formatted(emailForToken)))
                .andExpect(status().isOk());

        String body = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"pw123456"} """.formatted(emailForToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private void acceptAll(String token) throws Exception {
        mockMvc.perform(post("/api/v1/users/me/consents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":["AGE_OVER_14","TERMS_OF_SERVICE","PRIVACY_COLLECTION_USE",
                                  "SENSITIVE_INFORMATION_PROCESSING","AI_ANALYSIS_DISCLAIMER"]} """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allRequiredForSkinAnalysis").value(true));
    }

    private Integer consentTypeCount(String type) {
        return jdbc.queryForObject("""
                select count(*) from user_consent
                where user_id = (select id from users where email = ?)
                  and consent_type = ?
                """, Integer.class, emailForToken, type);
    }
}
