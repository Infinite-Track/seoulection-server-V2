package com.seoulection.gateway;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 공개 경로 목록이 계약({@code contracts/gateway-routes.md})과 일치하는지 고정한다.
 *
 * <p>🔴 <b>상태코드만 보면 못 잡는다</b>(likely-mistakes #12). 401 은 어차피 나온다 —
 * 본문의 {@code error.code} 와 {@code WWW-Authenticate} 헤더까지 단언해야
 * "형식이 하류와 갈렸다"와 "사유가 헤더로 샜다"를 잡는다.
 *
 * <p>⚠️ 공개 경로는 하류로 <b>실제 전달</b>되므로 여기서는 401 이 아님만 본다 — 하류가 없으니
 * 502/503 이 나는 것이 정상이다. "통과했는가"의 판정 기준은 <b>401 이 아닌가</b>이다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        // 하류를 부르지 않도록 닿지 않는 주소로 돌린다. 라우팅 통과 여부만 보기 때문이다.
        "spring.cloud.gateway.server.webmvc.routes[0].id=sink",
        "spring.cloud.gateway.server.webmvc.routes[0].uri=http://127.0.0.1:1",
        "spring.cloud.gateway.server.webmvc.routes[0].predicates[0]=Path=/api/v1/**",
})
class GatewayPublicPathTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    @DisplayName("공개 목록의 경로는 토큰 없이도 인증에 막히지 않는다")
    void publicPathsPassWithoutToken() throws Exception {
        mockMvc.perform(get("/api/v1/home")).andExpect(status().is(not401()));
        mockMvc.perform(get("/api/v1/products")).andExpect(status().is(not401()));
        mockMvc.perform(get("/api/v1/products/1")).andExpect(status().is(not401()));
        mockMvc.perform(get("/api/v1/legal/TERMS_OF_SERVICE")).andExpect(status().is(not401()));
        mockMvc.perform(get("/api/v1/survey/questions")).andExpect(status().is(not401()));
        mockMvc.perform(post("/api/v1/auth/login")).andExpect(status().is(not401()));
        mockMvc.perform(post("/api/v1/auth/signup")).andExpect(status().is(not401()));
        mockMvc.perform(post("/api/v1/auth/refresh")).andExpect(status().is(not401()));
        mockMvc.perform(post("/api/v1/auth/google")).andExpect(status().is(not401()));
        mockMvc.perform(post("/api/v1/auth/apple")).andExpect(status().is(not401()));
        mockMvc.perform(post("/api/v1/products/guest-recommend")).andExpect(status().is(not401()));
        mockMvc.perform(post("/api/v1/products/guest-recommend/detail")).andExpect(status().is(not401()));
        mockMvc.perform(post("/api/v1/products/guest-photo-recommend")).andExpect(status().is(not401()));
        mockMvc.perform(post("/api/v1/products/guest-demo-recommend")).andExpect(status().is(not401()));
        mockMvc.perform(get("/api/v1/demo-faces")).andExpect(status().is(not401()));
        mockMvc.perform(post("/api/v1/skin/guest-analyze")).andExpect(status().is(not401()));
        mockMvc.perform(post("/api/v1/feedback")).andExpect(status().is(not401()));
    }

    @Test
    @DisplayName("비회원 분석을 회원 리포트로 저장하는 claim 은 공개가 아니다")
    void guestClaimIsNotPublic() throws Exception {
        mockMvc.perform(post("/api/v1/skin/guest-analyze/claim")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("기피 성분 그룹·자동완성은 공개다(/api/v1/products/* 에 포함)")
    void avoidIngredientLookupsArePublic() throws Exception {
        mockMvc.perform(get("/api/v1/products/avoid-ingredient-groups")).andExpect(status().is(not401()));
        mockMvc.perform(get("/api/v1/products/avoid-ingredient-suggestions").param("q", "di"))
                .andExpect(status().is(not401()));
    }

    @Test
    @DisplayName("🔴 For Your Skin(GET /products/for-you)은 공개가 아니다 — 공개 패턴 /api/v1/products/* 에 같이 새면 안 된다")
    void forYouIsNotPublic() throws Exception {
        mockMvc.perform(get("/api/v1/products/for-you"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("🔴 답변 제출(POST /survey)은 공개가 아니다 — 문항 조회가 공개라고 같이 새면 안 된다")
    void surveySubmitIsNotPublic() throws Exception {
        mockMvc.perform(post("/api/v1/survey"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("공개 목록에 없는 경로는 토큰 없이 401 — 본문 형식까지 하류와 같다")
    void protectedPathsRequireToken() throws Exception {
        for (String path : new String[]{
                "/api/v1/users/me", "/api/v1/skin/me", "/api/v1/survey/me",
                "/api/v1/product-likes", "/api/v1/recommendations/history",
                // 알림은 공개 경로가 하나도 없다 — 목록·기기 전부 본인 것이다.
                "/api/v1/notifications", "/api/v1/notifications/devices"}) {
            mockMvc.perform(get(path))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.data").doesNotExist())
                    .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"))
                    .andExpect(jsonPath("$.error.message").value("Please log in."));
        }
    }

    @Test
    @DisplayName("🔴 실패 사유가 WWW-Authenticate 헤더로 새지 않는다")
    void failureReasonDoesNotLeakThroughHeader() throws Exception {
        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
    }

    @Test
    @DisplayName("🔴 하류에 닿지 못하면 503 이다 — 500 이면 게이트웨이가 고장난 것으로 읽힌다")
    void unreachableDownstreamIs503() throws Exception {
        // ⚠️ 이 테스트가 없으면 아래 not503() 판정이 무의미해진다. 실제로 이 경로가
        //    500 으로 새고 있었고, 스택을 띄워서야 드러났다(2026-09-03).
        //    원인: 프록시는 IOException 이 아니라 그것을 감싼 ResourceAccessException 을 던진다.
        mockMvc.perform(get("/api/v1/home"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("SERVICE_UNAVAILABLE"));
    }

    /**
     * 인증을 통과했다는 판정 기준.
     *
     * <p>⚠️ 하류(127.0.0.1:1)가 없으므로 통과한 요청은 <b>503</b> 이 된다. "401 이 아님"으로만
     * 판정하면 404(라우트 미등록)·500(오류 형식 깨짐)까지 통과시켜 아무것도 지키지 못한다.
     */
    private static org.hamcrest.Matcher<Integer> not401() {
        return org.hamcrest.Matchers.is(503);
    }
}
