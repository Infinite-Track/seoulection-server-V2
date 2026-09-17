package com.seoulection.identity.auth;

import com.seoulection.identity.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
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
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 내 정보 조회·수정과 피부 프로필 — <b>진짜 토큰과 진짜 Redis/Postgres</b>로 끝까지 확인한다.
 *
 * <p>슬라이스({@code @WebMvcTest})를 쓰지 않는 이유: Boot 4의 웹 슬라이스는 security 자동설정을
 * 하나도 안 불러와서, 인증이 <b>안 걸린 채로 초록불</b>이 난다(likely-mistakes #11).
 * "보호돼 있나"를 묻는 테스트가 보호를 안 태우면 아무것도 검증하지 않는 것과 같다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MyPageIntegrationTest {

    private static final String PASSWORD = "pw123456";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    private String email;
    private String accessToken;
    private String refreshToken;

    @BeforeEach
    void signUpAndLogin() throws Exception {
        email = "me-%s@b.com".formatted(System.nanoTime());
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s","nickname":"다연","ageOver14":true,"birthYear":1998}""".formatted(email, PASSWORD)))
                .andExpect(status().isOk());

        JsonNode tokens = login();
        accessToken = tokens.get("accessToken").asString();
        refreshToken = tokens.get("refreshToken").asString();
        mockMvc.perform(post("/api/v1/users/me/consents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":["AGE_OVER_14","TERMS_OF_SERVICE","PRIVACY_COLLECTION_USE",
                                  "SENSITIVE_INFORMATION_PROCESSING","AI_ANALYSIS_DISCLAIMER"]} """))
                .andExpect(status().isOk());
    }

    // ── 내 정보 조회·수정 ────────────────────────────────────────────────

    @Test
    @DisplayName("내 정보를 조회한다 — 비밀번호는 응답에 없다")
    void me_returnsMyInfo() throws Exception {
        mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.nickname").value("다연"))
                // 해시라도 내보낼 이유가 없다. 새면 오프라인 크래킹의 입력이 된다.
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @DisplayName("★ 토큰 없이 내 정보를 부르면 401 — SecurityConfig에 아무것도 안 적어도 보호된다")
    void me_withoutToken_isRejected() throws Exception {
        // 여기서 200이 나오면 "기본값이 보호"라는 전제가 깨진 것이다. 상태코드만이 아니라 본문 규약도 본다.
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("닉네임을 수정하면 조회에도 반영된다")
    void updateNickname() throws Exception {
        mockMvc.perform(patch("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"새닉네임"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("새닉네임"));

        mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(jsonPath("$.nickname").value("새닉네임"))
                .andExpect(jsonPath("$.email").value(email)); // 닉네임만 바뀌고 이메일은 그대로
    }

    @Test
    @DisplayName("빈 닉네임은 400 INVALID_INPUT")
    void updateNickname_blank_isRejected() throws Exception {
        mockMvc.perform(patch("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"  "}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // ── 비밀번호 변경 ───────────────────────────────────────────────────

    @Test
    @DisplayName("★ 비밀번호를 바꾸면 다른 기기의 액세스 토큰이 즉시 죽는다")
    void changePassword_killsOtherDeviceAccessTokenImmediately() throws Exception {
        // 다른 기기에서도 로그인해 둔 상태(같은 계정, 다른 토큰).
        String otherDeviceAccess = login().get("accessToken").asString();
        assertThat(meStatus(otherDeviceAccess)).isEqualTo(200);

        changePassword(PASSWORD, "newpw7890").andExpect(status().isOk());

        // 여기서 200이 나오면 비밀번호 변경이 무의미하다 — 털렸다고 생각해 바꿨는데
        // 공격자 세션이 남은 30분간 그대로 살아있다는 뜻이다.
        assertThat(meStatus(otherDeviceAccess))
                .as("비밀번호를 바꾸면 다른 기기의 토큰은 만료를 기다리지 않고 즉시 죽어야 한다")
                .isEqualTo(401);
    }

    @Test
    @DisplayName("★ 비밀번호를 바꾸면 다른 기기의 리프레시 토큰으로 갱신할 수 없다")
    void changePassword_killsOtherDeviceRefreshToken() throws Exception {
        String otherDeviceRefresh = login().get("refreshToken").asString();

        changePassword(PASSWORD, "newpw7890").andExpect(status().isOk());

        // 이 검사가 없으면 도장이 무력화된다: 공격자가 옛 리프레시로 갱신하면
        // iat가 '지금'인 새 액세스 토큰이 나와 도장을 그냥 통과해 버린다.
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken":"%s"}""".formatted(otherDeviceRefresh)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("★ 비밀번호를 바꾼 기기는 새 토큰으로 계속 쓸 수 있다 (재로그인 강요 안 함)")
    void changePassword_returnsWorkingTokensForCurrentDevice() throws Exception {
        JsonNode reissued = objectMapper.readTree(changePassword(PASSWORD, "newpw7890")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        String newAccess = reissued.get("accessToken").asString();
        assertThat(newAccess).isNotEqualTo(accessToken);

        // 방금 발급한 토큰까지 도장에 걸려 죽으면(= 순서를 거꾸로 짰으면) 여기서 401이 난다.
        assertThat(meStatus(newAccess))
                .as("변경을 요청한 기기는 새 토큰으로 즉시 이어서 쓸 수 있어야 한다")
                .isEqualTo(200);

        // 새 리프레시도 살아 있어야 한다.
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken":"%s"}""".formatted(reissued.get("refreshToken").asString())))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("바뀐 비밀번호로 로그인되고, 옛 비밀번호로는 안 된다")
    void changePassword_actuallyChangesTheCredential() throws Exception {
        changePassword(PASSWORD, "newpw7890").andExpect(status().isOk());

        loginWith("newpw7890").andExpect(status().isOk());
        loginWith(PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("★ 현재 비밀번호가 틀리면 400 — 401이 아니다 (토큰은 멀쩡하다)")
    void changePassword_wrongCurrentPassword() throws Exception {
        // 401을 주면 클라이언트가 "로그인 만료"로 오해해 토큰 갱신을 시도한다.
        // 갱신은 성공하는데 화면은 여전히 안 되는 이상한 상태가 된다.
        changePassword("wrong-password", "newpw7890")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_PASSWORD"));

        // 그리고 당연히 비밀번호는 안 바뀌어야 한다.
        loginWith(PASSWORD).andExpect(status().isOk());
    }

    @Test
    @DisplayName("토큰 없이 비밀번호를 바꾸려 하면 401")
    void changePassword_withoutToken_isRejected() throws Exception {
        mockMvc.perform(patch("/api/v1/users/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"%s","newPassword":"newpw7890"}""".formatted(PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    // ── 내 피부 프로필 ──────────────────────────────────────────────────

    @Test
    @Disabled("👥 skin-service 담당자에게 인계 — 이 검증은 GET /api/v1/skin/me 를 부르는데 그 엔드포인트는 identity 에 없다. 어제 user/ 테스트 디렉터리를 통째로 옮기면서 딸려온 것이다. skin 이 모듈로 분리되면 **이 메서드들을 그대로** 그쪽으로 옮길 것. 특히 skinProfile_isScopedToTheTokenOwner 는 FR-011(남의 리포트를 볼 수 없다) 검증이라 버리면 안 된다.")
    @DisplayName("아직 분석하지 않았으면 404가 아니라 200 + report: null (분석 전은 정상 상태다)")
    void skinProfile_beforeAnyAnalysis_isEmptyNotError() throws Exception {
        mockMvc.perform(get("/api/v1/skin/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.report").doesNotExist()); // null → 필드가 비어 있다
    }

    @Test
    @Disabled("👥 skin-service 담당자에게 인계 — 이 검증은 GET /api/v1/skin/me 를 부르는데 그 엔드포인트는 identity 에 없다. 어제 user/ 테스트 디렉터리를 통째로 옮기면서 딸려온 것이다. skin 이 모듈로 분리되면 **이 메서드들을 그대로** 그쪽으로 옮길 것. 특히 skinProfile_isScopedToTheTokenOwner 는 FR-011(남의 리포트를 볼 수 없다) 검증이라 버리면 안 된다.")
    @DisplayName("분석하고 나면 최신 리포트가 프로필로 조회된다")
    void skinProfile_afterAnalysis_returnsLatestReport() throws Exception {
        analyze();

        mockMvc.perform(get("/api/v1/skin/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.report.skinReportId").isNumber())
                .andExpect(jsonPath("$.report.skinType").isNotEmpty())
                .andExpect(jsonPath("$.report.topConcerns.length()").value(3)); // 핵심 불변식
    }

    @Test
    @Disabled("👥 skin-service 담당자에게 인계 — 이 검증은 GET /api/v1/skin/me 를 부르는데 그 엔드포인트는 identity 에 없다. 어제 user/ 테스트 디렉터리를 통째로 옮기면서 딸려온 것이다. skin 이 모듈로 분리되면 **이 메서드들을 그대로** 그쪽으로 옮길 것. 특히 skinProfile_isScopedToTheTokenOwner 는 FR-011(남의 리포트를 볼 수 없다) 검증이라 버리면 안 된다.")
    @DisplayName("★ 남의 프로필은 볼 수 없다 — 조회가 토큰의 userId로만 시작한다")
    void skinProfile_isScopedToTheTokenOwner() throws Exception {
        analyze(); // 내 리포트를 하나 만들어 둔다

        // 다른 사용자로 가입·로그인하면, 내 리포트가 아니라 자기 것(=없음)이 보여야 한다.
        String strangerAccess = signUpAndLoginAsSomeoneElse();

        mockMvc.perform(get("/api/v1/skin/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + strangerAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.report").doesNotExist());
    }

    @Test
    @Disabled("👥 skin-service 담당자에게 인계 — 이 검증은 GET /api/v1/skin/me 를 부르는데 그 엔드포인트는 identity 에 없다. 어제 user/ 테스트 디렉터리를 통째로 옮기면서 딸려온 것이다. skin 이 모듈로 분리되면 **이 메서드들을 그대로** 그쪽으로 옮길 것. 특히 skinProfile_isScopedToTheTokenOwner 는 FR-011(남의 리포트를 볼 수 없다) 검증이라 버리면 안 된다.")
    @DisplayName("토큰 없이 피부 프로필을 부르면 401")
    void skinProfile_withoutToken_isRejected() throws Exception {
        mockMvc.perform(get("/api/v1/skin/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    // ── 회원 탈퇴 ───────────────────────────────────────────────────────

    @Test
    @DisplayName("★ 탈퇴하면 204 + 모든 토큰이 죽고 재로그인도 안 된다 (soft-delete)")
    void withdraw_killsAllSessionsAndBlocksLogin() throws Exception {
        // 다른 기기에서도 로그인해 둔 상태(같은 계정, 다른 토큰).
        String otherDeviceAccess = login().get("accessToken").asString();
        assertThat(meStatus(otherDeviceAccess)).isEqualTo(200);

        withdraw().andExpect(status().isNoContent());

        // 다른 기기 토큰도 만료를 기다리지 않고 즉시 죽는다(세대 무효화).
        assertThat(meStatus(otherDeviceAccess))
                .as("탈퇴하면 다른 기기 토큰도 즉시 죽어야 한다")
                .isEqualTo(401);
        // 탈퇴한 계정으로는 재로그인 불가 — @SQLRestriction으로 조회에서 사라져 자격증명 검증에서 튕긴다.
        loginWith(PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("토큰 없이 탈퇴하려 하면 401")
    void withdraw_withoutToken_isRejected() throws Exception {
        mockMvc.perform(delete("/api/v1/users/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("★ 탈퇴한 이메일로 다시 가입할 수 있다 — 탈퇴 행이 unique를 점유하지 않는다")
    void withdraw_thenSameEmailSignup_succeeds() throws Exception {
        withdraw().andExpect(status().isNoContent());

        // 예전에는 여기서 409였다. soft-delete 행이 email 의 unique 를 계속 점유해서 탈퇴한 사람이 같은 계정으로
        // 영영 돌아올 수 없었다. V4 가 unique 를 활성 행 전용 부분 인덱스(uk_users_email_active)로 바꿨다.
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s","nickname":"재가입","ageOver14":true,"birthYear":1998}""".formatted(email, PASSWORD)))
                .andExpect(status().isOk());

        // 옛 계정이 되살아난 것이 아니라 새 계정이다 — 닉네임이 그 증거다.
        String reAccess = login().get("accessToken").asString();
        mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + reAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.nickname").value("재가입"));
    }

    // ── 헬퍼 ───────────────────────────────────────────────────────────

    private ResultActions withdraw() throws Exception {
        return mockMvc.perform(delete("/api/v1/users/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken));
    }

    private JsonNode login() throws Exception {
        return objectMapper.readTree(loginWith(PASSWORD)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private ResultActions loginWith(String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"%s"}""".formatted(email, password)));
    }

    private ResultActions changePassword(String current, String next) throws Exception {
        return mockMvc.perform(patch("/api/v1/users/me/password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"currentPassword":"%s","newPassword":"%s"}""".formatted(current, next)));
    }

    private int meStatus(String access) throws Exception {
        return mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
                .andReturn().getResponse().getStatus();
    }

    private void analyze() throws Exception {
        MockMultipartFile selfie = new MockMultipartFile(
                "image", "selfie.jpg", "image/jpeg", "fake-image-bytes".getBytes());
        mockMvc.perform(multipart("/api/v1/skin/analyze").file(selfie)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk());
    }

    private String signUpAndLoginAsSomeoneElse() throws Exception {
        String other = "stranger-%s@b.com".formatted(System.nanoTime());
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s","nickname":"남","ageOver14":true,"birthYear":1998}""".formatted(other, PASSWORD)))
                .andExpect(status().isOk());

        JsonNode tokens = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}""".formatted(other, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        return tokens.get("accessToken").asString();
    }
}
