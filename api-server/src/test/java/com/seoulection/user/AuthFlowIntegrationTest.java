package com.seoulection.user;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.skin.domain.repository.SkinReportRepository;
import com.seoulection.user.domain.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 씨앗 기능이 <b>토큰 위에서</b> 끝까지 도는지 확인하는 통합 테스트.
 * 가입 → 로그인 → 발급받은 진짜 JWT로 분석 → 리포트가 그 사용자에게 귀속 저장.
 *
 * <p>슬라이스 테스트는 {@code TokenVerifier}를 모킹하므로 "진짜 서명된 토큰이 진짜 필터를 통과하는지"는
 * 검증하지 못한다. 여기서는 <b>모킹 없이</b> 전체 컨텍스트로 그 경로를 태운다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthFlowIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper; // Jackson 3 — tools.jackson.*

    @Autowired
    SkinReportRepository skinReportRepository;

    @Autowired
    UserRepository userRepository;

    @Test
    @DisplayName("가입 → 로그인 → 진짜 토큰으로 분석 → 리포트가 그 사용자에게 귀속된다")
    void signupLoginAnalyze_reportBelongsToTokenSubject() throws Exception {
        String email = "flow-%s@b.com".formatted(System.nanoTime());

        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"pw123456","nickname":"다연","ageOver14":true,"birthYear":1998}""".formatted(email)))
                .andExpect(status().isOk());

        String loginBody = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"pw123456"}""".formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode login = objectMapper.readTree(loginBody);
        String accessToken = login.get("accessToken").asString();
        long userId = login.get("user").get("id").asLong();
        assertThat(accessToken).isNotBlank();

        mockMvc.perform(post("/api/v1/users/me/consents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":["AGE_OVER_14","TERMS_OF_SERVICE","PRIVACY_COLLECTION_USE",
                                  "SENSITIVE_INFORMATION_PROCESSING","AI_ANALYSIS_DISCLAIMER"]} """))
                .andExpect(status().isOk());

        MockMultipartFile selfie = new MockMultipartFile(
                "image", "selfie.jpg", "image/jpeg", "fake-image-bytes".getBytes());

        String analyzeBody = mockMvc.perform(multipart("/api/v1/skin/analyze").file(selfie)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories.length()").value(10))
                .andReturn().getResponse().getContentAsString();

        long reportId = objectMapper.readTree(analyzeBody).get("skinReportId").asLong();

        // 저장된 리포트의 주인이 '토큰이 지목한 사용자'인가 (FR-010)
        assertThat(skinReportRepository.findById(reportId))
                .isPresent()
                .get()
                .satisfies(report -> assertThat(report.userId()).isEqualTo(userId));
    }

    /**
     * 화면·검증만으로는 이 기능이 "된 것처럼" 보인다 — 체크박스를 강제하고 400도 잘 나오는데
     * 정작 <b>DB에 아무것도 안 남는</b> 상태가 가능하다(매핑 한 줄만 빠뜨려도 그렇게 된다).
     * 동의는 남기는 게 목적이므로 실제 컬럼에 값이 들어갔는지까지 본다.
     */
    @Test
    @DisplayName("가입하면 만 14세 확인 시각이 실제로 DB에 저장된다")
    void signup_persistsAgeConfirmedAt() throws Exception {
        String email = "age-%s@b.com".formatted(System.nanoTime());
        Instant before = Instant.now();

        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"pw123456","nickname":"다연","ageOver14":true,"birthYear":1998}""".formatted(email)))
                .andExpect(status().isOk());

        assertThat(userRepository.findByEmail(email))
                .isPresent()
                .get()
                .satisfies(user -> assertThat(user.ageConfirmedAt())
                        .isNotNull()
                        .isBetween(before.minusSeconds(5), Instant.now().plusSeconds(5)));
    }

    @Test
    @DisplayName("토큰 없이 분석을 부르면 401 — 실제 필터체인에서도 막힌다")
    void analyzeWithoutToken_returns401() throws Exception {
        MockMultipartFile selfie = new MockMultipartFile(
                "image", "selfie.jpg", "image/jpeg", "fake-image-bytes".getBytes());

        mockMvc.perform(multipart("/api/v1/skin/analyze").file(selfie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }
}
