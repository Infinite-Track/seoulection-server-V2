package com.seoulection.skin;

import com.jayway.jsonpath.JsonPath;
import com.seoulection.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 유료 외부 분석 API를 지키는 <b>실제 방어선</b>이 엔드포인트에 걸려 있는지 본다.
 *
 * <p>단위 테스트({@code RedisRateLimiterTest})는 카운터가 센다는 것만 증명한다. 그 카운터를
 * <b>분석 경로에 실제로 연결했는지</b>는 별개 문제다 — 서비스에서 호출 한 줄을 빠뜨려도 단위 테스트는
 * 전부 초록이고, 그 상태로 배포하면 방어가 0인 채 "구현했다"가 된다.
 *
 * <p>한도는 테스트에서 낮춰 잡는다(정식 2회는 그대로, 게스트 1회도 그대로 — 운영 기본값과 같다).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = {
        // ⚠️ 이 클래스의 테스트들은 같은 Redis와 같은 IP(127.0.0.1)를 공유한다. 발급 한도를 기본값으로
        //    두면 앞선 테스트가 버킷을 갉아먹어 뒤 테스트가 엉뚱하게 429를 받는다(실제로 그렇게 깨졌다).
        //    여기서 볼 것은 <b>분석</b> 한도이므로 발급은 넉넉히 열어 둔다.
        //    발급 한도 자체는 GuestIssueRateLimitIntegrationTest가 따로 검증한다.
        "auth.guest.rate-limit.limit=100"
})
class AnalyzeRateLimitIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    @DisplayName("★ 게스트는 분석 1회 — 2회째는 429이고 Retry-After가 붙는다")
    void guest_isLimitedToOneAnalysis() throws Exception {
        String token = issueGuestToken();

        analyze(token).andExpect(status().isOk());

        var blocked = analyze(token)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"))
                .andReturn();

        // 429만 주고 언제 풀리는지 안 알려주면 클라이언트는 계속 두드리는 수밖에 없다.
        String retryAfter = blocked.getResponse().getHeader(HttpHeaders.RETRY_AFTER);
        assertThat(retryAfter).isNotNull();
        assertThat(Long.parseLong(retryAfter)).isPositive();
    }

    @Test
    @DisplayName("★ 정식 사용자는 7일에 2회 — 3회째가 429")
    void user_isLimitedToTwoPerWeek() throws Exception {
        String token = signUpAndLogin();

        analyze(token).andExpect(status().isOk());
        analyze(token).andExpect(status().isOk());
        analyze(token)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"));
    }

    @Test
    @DisplayName("★ 게스트로 쓴 횟수는 가입 후에도 이어진다 — 승격이 PK를 유지하므로 우회가 안 된다")
    void quotaCarriesOverThroughPromotion() throws Exception {
        String guestToken = issueGuestToken();
        analyze(guestToken).andExpect(status().isOk());   // 게스트 몫 1회 소진

        // 같은 users 행이 승격되므로 카운터 키(analyze:user:{id})도 그대로다.
        String email = "quota-" + System.nanoTime() + "@b.com";
        mockMvc.perform(post("/api/v1/auth/signup")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + guestToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signUpBody(email)))
                .andExpect(status().isOk());

        String userToken = login(email);

        // 정식 한도는 2회인데 이미 1회를 썼으므로 1회만 더 된다.
        // 카운터가 초기화된다면 여기서 2회 다 통과해 "게스트 1 + 정식 2 = 3회"가 된다.
        analyze(userToken).andExpect(status().isOk());
        analyze(userToken).andExpect(status().isTooManyRequests());
    }

    private ResultActions analyze(String token) throws Exception {
        MockMultipartFile image = new MockMultipartFile(
                "image", "selfie.jpg", MediaType.IMAGE_JPEG_VALUE, "fake-jpeg-bytes".getBytes());
        return mockMvc.perform(multipart("/api/v1/skin/analyze").file(image)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private String issueGuestToken() throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/guest"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private String signUpAndLogin() throws Exception {
        String email = "ratelimit-" + System.nanoTime() + "@b.com";
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signUpBody(email)))
                .andExpect(status().isOk());
        return login(email);
    }

    private String login(String email) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"secret1234"}""".formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private String signUpBody(String email) {
        return """
                {"email":"%s","password":"secret1234","nickname":"n","ageOver14":true,"birthYear":1998}"""
                .formatted(email);
    }
}
