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
    @DisplayName("★ /actuator/health는 토큰 없이 200 — 이게 막히면 배포가 조용히 롤백된다")
    void actuatorHealth_isOpenWithoutToken() throws Exception {
        // 컨테이너 healthcheck가 이 경로를 토큰 없이 부른다. permitAll이 빠지면 401을 받아
        // 컨테이너가 영영 unhealthy가 되고, deploy.sh의 up -d --wait이 실패해 앱이 멀쩡한데도
        // 이미지가 롤백된다. 그때 로그에는 "healthcheck 실패"만 남아 원인을 앱에서 찾게 된다.
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                // 상세를 끈 것까지 함께 못 박는다(show-details=never). 켜지면 컴포넌트별 상태와
                // 그 안의 접속 정보가 이 공개 경로로 나간다.
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    @DisplayName("health 외의 actuator 경로는 토큰 없이 열리지 않는다 — /actuator/env가 200이면 설정값이 샌다")
    void otherActuatorEndpoints_areNotPubliclyReadable() throws Exception {
        // permitAll은 /actuator/health 하나뿐이므로 나머지는 anyRequest().authenticated()에 걸린다.
        // ⚠️ 상태코드를 401로 단언하지 않는 이유: Security 필터는 DispatcherServlet보다 앞이라
        //    매핑이 없어도(노출 목록에 없어서) 401이 나온다. 즉 401은 "없다"와 "있는데 막혔다"를
        //    구분하지 못한다. 여기서 지키려는 성질은 하나다 — <b>익명으로 읽히지 않는다.</b>
        MvcResult result = mockMvc.perform(get("/actuator/env")).andReturn();
        assertThat(result.getResponse().getStatus()).isNotEqualTo(200);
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

    private String bodyOf(org.springframework.test.web.servlet.ResultActions actions) throws Exception {
        return actions.andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
    }
}
