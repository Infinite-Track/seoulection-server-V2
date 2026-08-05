package com.seoulection.common.security;

import com.seoulection.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 인증 <b>경계</b> 자체를 검증한다 — 개별 컨트롤러가 아니라 {@link SecurityConfig}의 보호/공개 목록이 대상.
 *
 * <p>슬라이스가 아니라 {@code @SpringBootTest}인 이유: Boot 4의 {@code @WebMvcTest}는 Security 자동설정을
 * 안 불러오므로(likely-mistakes #11), "무엇이 실제로 보호되는가"를 슬라이스로 물으면 답이 신뢰할 수 없다.
 * 전체 컨텍스트에서 진짜 필터체인에 물어본다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SecurityBoundaryTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    @DisplayName("★ 보호가 기본값 — 공개 목록에 없는 경로는 아무 조치 없이도 401 (SC-004)")
    void unlistedPath_isProtectedByDefault() throws Exception {
        // 아직 존재하지도 않는 엔드포인트. 새 도메인을 추가한 개발자가 SecurityConfig를 건드리지 않아도
        // 보호가 걸린다는 뜻이다. 여기서 401이 아닌 다른 게 나오면 "빠뜨림 = 노출"이 된다.
        mockMvc.perform(post("/api/v1/some/future/endpoint"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("공개 엔드포인트는 토큰 없이 도달한다 — 401이 아니어야 한다")
    void publicEndpoints_reachableWithoutToken() throws Exception {
        // 로그인: 자격증명이 틀려도 '인증 필요(401 UNAUTHENTICATED)'가 아니라 '자격증명 오류'여야 한다.
        // 즉 필터가 막은 게 아니라 컨트롤러까지 도달했다는 뜻.
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nobody@b.com","password":"whatever12"}"""))
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"));

        // 회원가입: 입력 검증까지 도달(400)하면 공개라는 증거.
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"","password":"pw123456","nickname":"x","ageOver14":true,"birthYear":1998}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        // 상품 단건 조회: 401이 아니기만 하면 된다(존재하지 않는 ID라 4xx는 정상).
        MvcResult result = mockMvc.perform(get("/api/v1/products/nonexistent")).andReturn();
        assertThat(result.getResponse().getStatus()).isNotEqualTo(401);
    }

    @Test
    @DisplayName("보호 엔드포인트는 토큰 없이 401 (상품 추천도 피부 분석과 동일하게 막힌다)")
    void protectedEndpoints_requireToken() throws Exception {
        mockMvc.perform(post("/api/v1/products/recommend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skinReportId":1,"limit":5}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("★ 인증 실패 사유가 응답으로 새지 않는다 — 본문도 헤더도 동일 (SC-003)")
    void failureReasons_areIndistinguishable() throws Exception {
        String noHeader = bodyOf(mockMvc.perform(post("/api/v1/products/recommend")
                .contentType(MediaType.APPLICATION_JSON).content("{}")));

        String malformed = bodyOf(mockMvc.perform(post("/api/v1/products/recommend")
                .contentType(MediaType.APPLICATION_JSON).content("{}")
                .header(HttpHeaders.AUTHORIZATION, "NotBearer xyz")));

        MvcResult forged = mockMvc.perform(post("/api/v1/products/recommend")
                        .contentType(MediaType.APPLICATION_JSON).content("{}")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiI5OTkifQ.WRONGSIGNATURE"))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertThat(noHeader).isEqualTo(malformed).isEqualTo(forged.getResponse().getContentAsString());

        // Spring Security 기본값은 WWW-Authenticate에 error_description="Jwt expired at ..."를 싣는다.
        // 본문만 통일하고 이걸 두면 만료인지 위조인지가 헤더로 새어나간다.
        String wwwAuthenticate = forged.getResponse().getHeader(HttpHeaders.WWW_AUTHENTICATE);
        assertThat(wwwAuthenticate).doesNotContain("error_description", "error=", "Jwt", "expired");
    }

    // ────────────────────────────── 게스트 등급 ──────────────────────────────

    @Test
    @DisplayName("게스트 진입은 공개 — 토큰 없이 액세스 토큰을 받는다(리프레시는 주지 않는다)")
    void guestEntry_isPublic() throws Exception {
        mockMvc.perform(post("/api/v1/auth/guest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                // 계약이다: 게스트 토큰은 갱신되지 않는다. 실수로 리프레시가 붙으면 여기서 깨진다.
                .andExpect(jsonPath("$.refreshToken").doesNotExist());
    }

    @Test
    @DisplayName("설문 문항은 공개 — 게스트 토큰을 받기 전에 설문 화면이 떠야 한다")
    void surveyQuestions_isPublic() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/survey/questions")).andReturn();
        assertThat(result.getResponse().getStatus()).isNotEqualTo(401);
    }

    @Test
    @DisplayName("★ 게스트 토큰으로 정식 사용자 전용 경로를 부르면 200이 아니라 403이다")
    void guestToken_cannotReachUserOnlyEndpoints() throws Exception {
        String guestToken = issueGuestToken();

        // ⚠️ "401이 나오나"를 묻지 않는다. 게스트 토큰은 <b>유효한</b> 토큰이라 인증은 통과한다.
        //    권한 분리가 빠지면 여기서 <b>200</b>이 나온다 — 그게 이 테스트가 잡으려는 사고다.
        for (String userOnlyPath : new String[]{"/api/v1/users/me", "/api/v1/product-likes",
                "/api/v1/recommendations/history"}) {
            mockMvc.perform(get(userOnlyPath).header(HttpHeaders.AUTHORIZATION, "Bearer " + guestToken))
                    .andExpect(status().isForbidden())
                    // 403 본문도 ApiResponse 규약을 지켜야 한다. Security 필터 구역이라
                    // GlobalExceptionHandler가 닿지 못하므로 전용 핸들러가 없으면 Boot 기본 JSON이 나간다.
                    .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        }
    }

    @Test
    @DisplayName("게스트 토큰으로 설문·피부 분석·추천에는 도달한다(403이 아니다)")
    void guestToken_reachesAdFunnelEndpoints() throws Exception {
        String guestToken = issueGuestToken();

        // 설문 제출은 게스트의 첫 단계다 — 통과해야 한다(빈 선택은 유효한 제출이다).
        mockMvc.perform(post("/api/v1/survey")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + guestToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":[],"concerns":[]}"""))
                .andExpect(status().isOk());

        // 추천은 인가를 통과해 컨트롤러까지 도달하면 된다(리포트가 없으니 4xx는 정상).
        // 여기서 403이 나오면 게스트 흐름의 마지막 단계가 막힌 것이다.
        MvcResult recommend = mockMvc.perform(post("/api/v1/products/recommend")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + guestToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skinReportId":1,"limit":5}"""))
                .andReturn();
        assertThat(recommend.getResponse().getStatus()).isNotEqualTo(403);
    }

    /** 실제 발급 경로로 진짜 게스트 토큰을 얻는다 — 손으로 만든 토큰은 검증 규칙을 우회할 수 있다. */
    private String issueGuestToken() throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/guest"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.read(body, "$.accessToken");
    }

    private String bodyOf(org.springframework.test.web.servlet.ResultActions actions) throws Exception {
        return actions.andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
    }
}
