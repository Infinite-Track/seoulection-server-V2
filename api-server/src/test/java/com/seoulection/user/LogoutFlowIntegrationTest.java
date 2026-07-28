package com.seoulection.user;

import com.seoulection.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 갱신·회전·로그아웃을 <b>진짜 토큰과 진짜 Redis</b>로 끝까지 확인한다.
 * 모킹이 없으므로 "실제로 죽는가"를 그대로 묻는다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LogoutFlowIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    StringRedisTemplate redis;

    private String email;
    private String accessToken;
    private String refreshToken;

    @BeforeEach
    void login() throws Exception {
        email = "logout-%s@b.com".formatted(System.nanoTime());
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"pw123456","nickname":"다연","ageOver14":true,"birthYear":1998}""".formatted(email)))
                .andExpect(status().isOk());

        JsonNode body = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"pw123456"}""".formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        accessToken = body.get("accessToken").asString();
        refreshToken = body.get("refreshToken").asString();
    }

    @Test
    @DisplayName("★ 로그아웃하면 아직 만료 전인 액세스 토큰이 즉시 죽는다 (SC-006)")
    void logout_killsLiveAccessTokenImmediately() throws Exception {
        // 로그아웃 직전: 이 토큰은 30분 중 29분 넘게 남아 있고, 멀쩡히 통한다.
        assertThat(analyzeStatus(accessToken)).isEqualTo(200);

        logout(accessToken, refreshToken).andExpect(status().isNoContent());

        // 로그아웃 직후: 남은 29분을 기다릴 필요 없이 즉시 거부되어야 한다.
        // 여기서 200이 나오면 블랙리스트를 도입한 유일한 이유가 사라진다.
        assertThat(analyzeStatus(accessToken))
                .as("로그아웃한 액세스 토큰은 남은 수명과 무관하게 즉시 무효여야 한다")
                .isEqualTo(401);
    }

    @Test
    @DisplayName("로그아웃하면 그 리프레시로 갱신할 수 없다")
    void logout_killsRefreshToken() throws Exception {
        logout(accessToken, refreshToken).andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken":"%s"}""".formatted(refreshToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("갱신하면 새 토큰 쌍을 받고, 갱신에 쓴 리프레시는 죽는다 (회전)")
    void refresh_rotates() throws Exception {
        JsonNode refreshed = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken":"%s"}""".formatted(refreshToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        String newAccess = refreshed.get("accessToken").asString();
        assertThat(refreshed.get("refreshToken").asString()).isNotEqualTo(refreshToken);
        assertThat(analyzeStatus(newAccess)).isEqualTo(200);

        // 한 번 쓴 리프레시는 다시 쓸 수 없다.
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken":"%s"}""".formatted(refreshToken)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("★ 만료된 리프레시로 갱신하면 401 — 사용자는 재로그인해야 한다")
    void expiredRefreshToken_cannotRefresh() throws Exception {
        // 저장소에서 리프레시를 지워 '2주 TTL이 지나 Redis가 키를 삭제한' 상태를 만든다.
        // (실제 만료를 2주 기다릴 수는 없다. 만료 = 키 부재이므로 결과가 동일하다.)
        redis.delete("refresh:" + refreshToken);

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken":"%s"}""".formatted(refreshToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
    }

    @Test
    @DisplayName("리프레시가 만료돼도 로그인은 된다 — 비밀번호로 신원을 다시 증명하는 것이라 무관하다")
    void expiredRefreshToken_doesNotBlockLogin() throws Exception {
        redis.delete("refresh:" + refreshToken); // 리프레시 만료 상태

        // 여기서 로그인까지 막으면 사용자가 영영 못 들어온다. 만료는 "다시 로그인하라"는 뜻이지
        // "이 계정을 잠근다"는 뜻이 아니다.
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"pw123456"}""".formatted(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());
    }

    @Test
    @DisplayName("로그아웃은 멱등하다 — 두 번째 호출이 500으로 터지지 않는다")
    void logout_isIdempotent() throws Exception {
        logout(accessToken, refreshToken).andExpect(status().isNoContent());

        // 이미 로그아웃한 액세스 토큰은 이제 블랙리스트에 있으므로 필터가 401로 막는다.
        // 서버 오류(500)가 아니라 인증 거부(401)로 떨어지는 것이 정상이다(FR-017).
        logout(accessToken, refreshToken).andExpect(status().isUnauthorized());
    }

    private org.springframework.test.web.servlet.ResultActions logout(String access, String refresh) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/logout")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + access)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"refreshToken":"%s"}""".formatted(refresh)));
    }

    private int analyzeStatus(String access) throws Exception {
        MockMultipartFile selfie = new MockMultipartFile(
                "image", "selfie.jpg", "image/jpeg", "fake-image-bytes".getBytes());
        return mockMvc.perform(multipart("/api/v1/skin/analyze").file(selfie)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
                .andReturn().getResponse().getStatus();
    }
}
