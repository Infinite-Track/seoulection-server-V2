package com.seoulection.identity.auth;

import com.jayway.jsonpath.JsonPath;
import com.seoulection.identity.TestcontainersConfiguration;
import com.seoulection.identity.auth.application.port.out.SocialIdTokenVerifier;
import com.seoulection.identity.auth.application.port.out.SocialIdTokenVerifier.SocialAccount;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 구글 로그인 — <b>가입과 로그인이 한 경로</b>이고, 발급된 토큰이 실제 보호 API에 통해야 한다.
 *
 * <p>구글 ID 토큰 검증 자체({@code GoogleIdTokenVerifier})는 여기서 모킹한다 — 진짜 토큰은
 * 구글이 발급하므로 테스트에서 만들 수 없다. 여기서 볼 것은 <b>검증을 통과한 뒤의 계약</b>이다:
 * 계정을 만드는가·기존 계정과 연결하는가·확인 안 된 이메일을 거부하는가·우리 토큰이 실제로 통하는가.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class GoogleLoginIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    SocialIdTokenVerifier socialIdTokenVerifier;

    @Test
    @DisplayName("★ 처음 온 구글 계정은 가입되고, 받은 토큰으로 보호 API에 도달한다")
    void firstTime_createsAccountAndIssuesUsableToken() throws Exception {
        String email = "newbie-" + System.nanoTime() + "@gmail.com";
        givenGoogleAccount(email, true, "구글닉");

        String body = login().andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        assertThat(countUsers(email)).as("계정이 만들어져야 한다").isEqualTo(1);

        // 발급한 토큰이 실제로 통하는지 — 여기서 401이면 "로그인은 됐는데 아무것도 못 하는" 상태다.
        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + JsonPath.read(body, "$.accessToken")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    @DisplayName("★ 두 번째 로그인은 계정을 새로 만들지 않는다 — 가입과 로그인이 한 경로다")
    void secondTime_reusesSameAccount() throws Exception {
        String email = "repeat-" + System.nanoTime() + "@gmail.com";
        givenGoogleAccount(email, true, "구글닉");

        login().andExpect(status().isOk());
        login().andExpect(status().isOk());

        assertThat(countUsers(email)).as("같은 이메일로 계정이 두 개 생기면 안 된다").isEqualTo(1);
    }

    @Test
    @DisplayName("🔴 확인되지 않은 이메일로는 기존 계정과 연결되지 않는다 — 계정 탈취 경로다")
    void unverifiedEmail_cannotTakeOverExistingAccount() throws Exception {
        // 피해자가 이메일/비밀번호로 먼저 가입해 둔다.
        String victimEmail = "victim-" + System.nanoTime() + "@gmail.com";
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"secret1234","nickname":"피해자","ageOver14":true,"birthYear":1998}"""
                                .formatted(victimEmail)))
                .andExpect(status().isOk());

        // 공격자가 그 주소를 적어 둔(확인은 안 된) 소셜 계정으로 들어온다.
        givenGoogleAccount(victimEmail, false, "공격자");

        login().andExpect(status().isUnauthorized());

        // 피해자는 원래 비밀번호로 그대로 로그인된다 = 계정이 넘어가지 않았다.
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"secret1234"}""".formatted(victimEmail)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("★ 확인된 이메일이면 기존 계정과 연결된다 — 새 계정을 만들지 않는다")
    void verifiedEmail_linksToExistingAccount() throws Exception {
        String email = "linked-" + System.nanoTime() + "@gmail.com";
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"secret1234","nickname":"기존","ageOver14":true,"birthYear":1998}"""
                                .formatted(email)))
                .andExpect(status().isOk());

        // 구글이 이메일 소유를 보증했다 = 그 사람은 비밀번호 재설정으로도 계정을 가져갈 수 있는 사람이다.
        givenGoogleAccount(email, true, "구글닉");

        login().andExpect(status().isOk());

        assertThat(countUsers(email)).as("연결이지 새 계정 생성이 아니다").isEqualTo(1);
    }

    @Test
    @DisplayName("🔴 신규인데 가입 정보를 빼고 보내면 400 SIGNUP_INFO_REQUIRED — 계정은 만들어지지 않는다")
    void newAccount_withoutSignUpInfo_isRejectedAndCreatesNothing() throws Exception {
        String email = "noage-" + System.nanoTime() + "@gmail.com";
        givenGoogleAccount(email, true, "닉");

        // 2026-08-10 이전에는 이것이 INVALID_INPUT(@NotNull 위반)이었다. 가입 정보를 선택값으로
        // 바꾸면서 코드가 바뀌었다 — 재방문자가 이 필드를 안 보내도 되게 하기 위해서다.
        // 🔴 바뀌면 안 되는 성질은 그대로다: <b>동의 기록 없이 계정이 생기지 않는다.</b>
        //    상태코드만 단언하면 그 성질을 놓친다(400이 나도 계정이 생겼을 수 있다).
        mockMvc.perform(post("/api/v1/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idToken":"whatever","birthYear":1998}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("SIGNUP_INFO_REQUIRED"));

        assertThat(countUsers(email)).as("가입 정보 없이 계정이 생기면 안 된다").isZero();
    }

    @Test
    @DisplayName("★ 재방문자는 가입 정보 없이 로그인된다 — 이 변경의 목적이다")
    void returningUser_needsNoSignUpInfo() throws Exception {
        String email = "returning-" + System.nanoTime() + "@gmail.com";
        givenGoogleAccount(email, true, "닉");

        login().andExpect(status().isOk());   // 1회차: 가입 정보를 담아 가입

        // 2회차: idToken만. 여기서 400이 나면 재방문자가 매번 출생연도를 입력해야 한다는 뜻이다.
        mockMvc.perform(post("/api/v1/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idToken":"fake-google-id-token"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        assertThat(countUsers(email)).as("계정이 하나 그대로여야 한다").isEqualTo(1);
    }

    @Test
    @DisplayName("🔴 만 14세를 false로 <b>명시</b>하면 400 — '안 보냄'과 '거부함'은 다르다")
    void explicitlyDeclinedAgeConfirmation_isRejected() throws Exception {
        String email = "declined-" + System.nanoTime() + "@gmail.com";
        givenGoogleAccount(email, true, "닉");

        // null은 통과시키되 false는 막아야 한다. @AssertTrue가 그 성질을 갖는다 —
        // 이 테스트가 없으면 @AssertTrue를 통째로 지워도 아무도 모른다.
        mockMvc.perform(post("/api/v1/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idToken":"whatever","ageOver14":false,"birthYear":1998}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        assertThat(countUsers(email)).as("거부했는데 계정이 생기면 안 된다").isZero();
    }

    @Test
    @DisplayName("구글 로그인 경로는 토큰 없이 열려 있다 — 토큰을 받기 전에 부르는 경로다")
    void endpoint_isPublic() throws Exception {
        givenGoogleAccount("public-" + System.nanoTime() + "@gmail.com", true, "닉");

        login().andExpect(status().isOk());
    }

    private void givenGoogleAccount(String email, boolean verified, String name) {
        given(socialIdTokenVerifier.verify(anyString()))
                .willReturn(new SocialAccount("google", "google-sub-" + email, email, verified, name));
    }

    private ResultActions login() throws Exception {
        return mockMvc.perform(post("/api/v1/auth/google")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"idToken":"fake-google-id-token","ageOver14":true,"birthYear":1998}"""));
    }

    private long countUsers(String email) {
        Long count = jdbc.queryForObject(
                "SELECT count(*) FROM users WHERE email = ?", Long.class, email);
        return count == null ? 0L : count;
    }
}
