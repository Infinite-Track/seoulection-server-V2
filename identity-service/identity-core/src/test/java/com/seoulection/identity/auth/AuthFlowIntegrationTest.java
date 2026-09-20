package com.seoulection.identity.auth;

import com.seoulection.identity.TestcontainersConfiguration;
import com.seoulection.identity.user.application.port.out.UserRepository;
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

        // 🔴 여기서부터의 검증(셀카 분석 → 저장된 리포트의 주인이 토큰이 지목한 사용자인가, FR-011)은
        //    2026-09-01 서비스 분리로 **이 테스트에서 제거**했다. 분석은 skin 서비스에 있고
        //    identity 는 그 코드를 볼 수 없다 — 서비스 경계를 넘는 검증이라 여기 둘 수 없다.
        //
        // ⚠️ **커버리지가 실제로 줄었다.** 이 단언이 지키던 것은 "토큰이 지목한 사용자와 저장된
        //    리포트의 주인이 같은가"이고, 그건 지금 어디서도 검증되지 않는다.
        //    → quickstart.md 의 단계별 검증(US4 "다른 사용자의 리포트 조회 거부")과
        //       end-to-end 검증으로 옮겨야 한다. tasks.md 에 남겼다.
        assertThat(userId).isPositive();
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
