package com.seoulection.identity.auth;

import com.jayway.jsonpath.JsonPath;
import com.seoulection.identity.TestcontainersConfiguration;
import com.seoulection.identity.auth.application.port.out.AppleAccountRevoker;
import com.seoulection.identity.auth.application.port.out.AppleIdentityVerifier;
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
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 애플 로그인·탈퇴 — 실제 DB(V3 마이그레이션의 {@code apple_subject})까지 닿는지 본다.
 *
 * <p>애플 토큰 검증·폐기는 모킹한다(애플만 서명·교환할 수 있다). 여기서 볼 것은 <b>그 뒤의 계약</b>이다:
 * sub 가 저장되는가·이메일 없이 sub 로 재로그인되는가·애플 계정 탈퇴가 코드를 요구하는가.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AppleLoginIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    AppleIdentityVerifier appleIdentityVerifier;

    @MockitoBean
    AppleAccountRevoker appleAccountRevoker;

    @Test
    @DisplayName("★ 처음 온 애플 계정은 sub 와 함께 저장되고, 재로그인은 이메일 없이 sub 로 같은 계정에 들어온다")
    void firstTimeStoresSubject_andReturningUsesSubject() throws Exception {
        String sub = "apple-sub-" + System.nanoTime();
        String email = sub + "@privaterelay.appleid.com";
        givenAppleAccount(sub, email, true);

        String body = login(true).andExpect(status().isOk())
                .andExpect(jsonPath("$.user.appleAccount").value(true))
                .andReturn().getResponse().getContentAsString();

        assertThat(jdbc.queryForObject("select apple_subject from users where email = ?", String.class, email))
                .as("V3 컬럼에 sub 가 실제로 저장돼야 재로그인이 된다").isEqualTo(sub);

        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + JsonPath.read(body, "$.accessToken")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appleAccount").value(true));

        // 애플은 재로그인 때 이메일을 안 줄 수 있다. 가입 정보도 안 보낸다(재방문자).
        givenAppleAccount(sub, null, false);
        login(false).andExpect(status().isOk());

        assertThat(jdbc.queryForObject("select count(*) from users where apple_subject = ?", Integer.class, sub))
                .as("같은 sub 로 계정이 두 개 생기면 안 된다").isEqualTo(1);
    }

    @Test
    @DisplayName("🔴 애플 계정 탈퇴는 코드 없이 400 이고 계정이 남는다. 코드가 있으면 폐기 후 204")
    void appleWithdrawalRequiresCode() throws Exception {
        String sub = "apple-sub-" + System.nanoTime();
        givenAppleAccount(sub, sub + "@privaterelay.appleid.com", true);
        String token = JsonPath.read(login(true).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.accessToken");

        willThrow(new IllegalArgumentException("Sign in with Apple again to delete this account."))
                .given(appleAccountRevoker).revoke(null, sub);
        mockMvc.perform(delete("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest());
        assertThat(activeUsers(sub)).as("폐기 실패면 계정을 지우지 않는다").isEqualTo(1);

        mockMvc.perform(delete("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appleAuthorizationCode\":\"fresh-code\"}"))
                .andExpect(status().isNoContent());
        verify(appleAccountRevoker).revoke("fresh-code", sub);
        assertThat(activeUsers(sub)).isZero();
    }

    private int activeUsers(String sub) {
        return jdbc.queryForObject("select count(*) from users where apple_subject = ? and deleted_at is null",
                Integer.class, sub);
    }

    private void givenAppleAccount(String sub, String email, boolean emailVerified) {
        given(appleIdentityVerifier.verify(anyString()))
                .willReturn(new SocialAccount("apple", sub, email, emailVerified, null));
    }

    private ResultActions login(boolean withSignUpInfo) throws Exception {
        String body = withSignUpInfo
                ? "{\"idToken\":\"fake-apple-id-token\",\"ageOver14\":true,\"birthYear\":1998}"
                : "{\"idToken\":\"fake-apple-id-token\"}";
        return mockMvc.perform(post("/api/v1/auth/apple").contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
