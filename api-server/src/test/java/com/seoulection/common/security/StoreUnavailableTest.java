package com.seoulection.common.security;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.user.application.AccessTokenBlacklist;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 토큰 저장소(Redis)가 죽었을 때의 동작 — <b>fail-closed</b>(FR-020).
 *
 * <p>취소 여부를 확인할 수 없으면 보호 기능을 거부한다. 다만 <b>401이 아니라 503</b>이다:
 * 401을 주면 클라이언트가 로그인 만료로 오해해 갱신을 시도하고, 그것도 실패해 사용자를 튕겨낸다.
 *
 * <p>블랙리스트 포트만 실패하게 바꾼다 — 실제 Redis 컨테이너를 죽이는 것보다 결정적이고 빠르다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class StoreUnavailableTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @MockitoBean
    AccessTokenBlacklist blacklist; // Redis가 죽은 상황을 흉내 낸다

    @Test
    @DisplayName("★ 저장소가 죽으면 보호 기능은 503 — 401이 아니다 (사용자를 강제 로그아웃시키지 않는다)")
    void storeDown_protectedEndpoint_returns503() throws Exception {
        String accessToken = loginAndGetAccessToken();

        // 이제부터 저장소가 죽는다: 취소 여부를 확인할 수 없다.
        given(blacklist.isRevoked(any())).willThrow(new RedisConnectionFailureException("redis down"));

        MockMultipartFile selfie = new MockMultipartFile(
                "image", "selfie.jpg", "image/jpeg", "fake-image-bytes".getBytes());

        MvcResult result = mockMvc.perform(multipart("/api/v1/skin/analyze").file(selfie)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isServiceUnavailable()) // 401이면 클라이언트가 로그아웃해 버린다
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("SERVICE_UNAVAILABLE"))
                .andReturn();

        // 내부 상세(Redis 주소·스택트레이스)가 응답으로 새지 않아야 한다(FR-013).
        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain("redis", "Redis", "Exception", "localhost");
    }

    @Test
    @DisplayName("저장소가 죽어도 보호 기능이 통과되지는 않는다 (확인 불가를 허용으로 처리하지 않는다)")
    void storeDown_doesNotFailOpen() throws Exception {
        String accessToken = loginAndGetAccessToken();
        given(blacklist.isRevoked(any())).willThrow(new RedisConnectionFailureException("redis down"));

        MockMultipartFile selfie = new MockMultipartFile(
                "image", "selfie.jpg", "image/jpeg", "fake-image-bytes".getBytes());

        int status = mockMvc.perform(multipart("/api/v1/skin/analyze").file(selfie)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andReturn().getResponse().getStatus();

        assertThat(status)
                .as("저장소 장애를 '통과'로 처리하면 로그아웃된 토큰이 되살아난다")
                .isNotEqualTo(200);
    }

    @Test
    @DisplayName("★ 저장소가 죽어도 공개 엔드포인트는 동작한다 — 토큰을 달고 불러도 503이 되면 안 된다")
    void storeDown_publicEndpoint_stillWorks() throws Exception {
        String accessToken = loginAndGetAccessToken();
        given(blacklist.isRevoked(any())).willThrow(new RedisConnectionFailureException("redis down"));

        // 프론트 HTTP 인터셉터는 보통 '모든' 요청에 액세스 토큰을 붙인다. 공개 엔드포인트에도 붙는다.
        // 필터는 경로를 모르므로 토큰이 있으면 무조건 검증을 시도하고, 그때 Redis에 닿는다.
        // 여기서 필터가 곧바로 503을 쓰고 체인을 끊으면 '공개' 엔드포인트가 통째로 죽는다.
        int status = mockMvc.perform(get("/api/v1/products/nonexistent")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andReturn().getResponse().getStatus();

        assertThat(status)
                .as("공개 엔드포인트는 토큰 검증이 필요 없으므로 저장소 장애와 무관해야 한다")
                .isNotEqualTo(503);
    }

    /** 로그인은 블랙리스트를 건드리지 않으므로 저장소가 죽기 전에 미리 토큰을 받아둔다. */
    private String loginAndGetAccessToken() throws Exception {
        String email = "store-%s@b.com".formatted(System.nanoTime());
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"pw123456","nickname":"다연","ageOver14":true,"birthYear":1998}""".formatted(email)))
                .andExpect(status().isOk());

        String body = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"pw123456"}""".formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        return objectMapper.readTree(body).get("accessToken").asString();
    }
}
