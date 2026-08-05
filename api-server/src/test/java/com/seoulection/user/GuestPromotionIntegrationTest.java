package com.seoulection.user;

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
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 광고 링크 유입 흐름의 <b>회수 지점</b>을 검증한다 — 게스트로 남긴 데이터가 가입 후에도 남는가.
 *
 * <p>이 기능의 값어치는 "게스트도 쓸 수 있다"가 아니라 <b>"게스트가 가입하면 그때까지의 결과가 계정에
 * 붙는다"</b>에 있다. 승격이 조용히 실패하면 사용자는 <b>가입은 성공했는데 결과가 사라진</b> 상태를
 * 만나고, 서버 로그에는 아무 오류도 남지 않는다 — 그래서 반드시 저장까지 확인한다.
 *
 * <p>{@code @SpringBootTest}인 이유는 {@code SecurityBoundaryTest}와 같다(likely-mistakes #11):
 * 인증이 얽힌 경로를 슬라이스로 물으면 답을 믿을 수 없다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class GuestPromotionIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    @DisplayName("★ 게스트로 낸 설문이 가입 후에도 그대로 남는다 — 같은 users 행이 승격되므로 이관이 없다")
    void guestSurvey_survivesSignUp() throws Exception {
        String guestToken = issueGuestToken();
        submitSurvey(guestToken);

        String email = "promoted-" + System.nanoTime() + "@b.com";
        signUp(email, guestToken).andExpect(status().isOk());

        // 가입한 계정으로 로그인해 조회하면, 게스트 시절 제출한 설문이 보여야 한다.
        // (userId가 안 바뀌었다는 것을 사용자 관점에서 확인하는 유일한 방법이다.)
        mockMvc.perform(get("/api/v1/survey/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + login(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response").exists())
                .andExpect(jsonPath("$.response.submittedAt").isNotEmpty());
    }

    @Test
    @DisplayName("토큰 없이 가입하면 평범한 신규 가입 — 승격 경로를 타지 않는다")
    void signUpWithoutGuestToken_createsNewAccount() throws Exception {
        String email = "plain-" + System.nanoTime() + "@b.com";
        signUp(email, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    /**
     * 승격은 게스트 행의 <b>내용만</b> 바꾸고 PK는 그대로 둔다. 그래서 가입 직전에 쓰던 게스트 토큰이
     * 만료 전까지 살아 있고, 그것이 이제 <b>정식 계정이 된 행</b>을 가리킨다. 이 토큰으로 가입을 한 번 더
     * 부를 수 있다면 방금 만든 계정의 이메일·비밀번호를 공격자 것으로 덮어쓸 수 있다.
     *
     * <p>방어는 두 겹이다 — {@code User.promote}의 재승격 차단, 그리고 승격 시 세대 무효화.
     * <b>실제로 먼저 걸리는 것은 세대 무효화</b>라, 2차 가입은 409가 아니라 승격 없는 <b>평범한 신규 가입</b>이
     * 된다(공격자는 자기 계정 하나를 얻을 뿐 피해자 계정에 닿지 못한다). 그래서 상태코드가 아니라
     * <b>피해자 계정이 무사한가</b>를 단언한다 — 지켜야 할 것이 그것이기 때문이다.
     */
    @Test
    @DisplayName("★ 옛 게스트 토큰으로 다시 가입해도 이미 승격된 계정을 덮어쓰지 못한다")
    void promotedAccount_cannotBeHijackedByStaleGuestToken() throws Exception {
        String guestToken = issueGuestToken();
        String victimEmail = "victim-" + System.nanoTime() + "@b.com";
        String victimId = JsonPath.read(
                signUp(victimEmail, guestToken).andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString(),
                "$.id").toString();

        // 아직 만료되지 않은 그 게스트 토큰으로 다른 이메일의 가입을 시도한다.
        String attackerEmail = "attacker-" + System.nanoTime() + "@b.com";
        String attackerId = JsonPath.read(
                signUp(attackerEmail, guestToken).andReturn().getResponse().getContentAsString(),
                "$.id").toString();

        // 1) 피해자의 행을 빼앗은 게 아니라 별개의 행이 생겼어야 한다.
        assertThat(attackerId).isNotEqualTo(victimId);

        // 2) 피해자는 <b>원래 자격증명 그대로</b> 로그인된다 = 이메일·비밀번호가 덮어써지지 않았다.
        assertThat(login(victimEmail)).isNotBlank();
    }

    private String issueGuestToken() throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/guest"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    /** 선택지 코드는 DB 마스터에 의존하므로 빈 배열로 낸다 — 여기서 볼 것은 "행이 남았는가"뿐이다. */
    private void submitSurvey(String token) throws Exception {
        mockMvc.perform(post("/api/v1/survey")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":[],"concerns":[]}"""))
                .andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions signUp(String email, String guestToken)
            throws Exception {
        var request = post("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"secret1234","nickname":"n","ageOver14":true,"birthYear":1998}"""
                        .formatted(email));
        if (guestToken != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + guestToken);
        }
        return mockMvc.perform(request);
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
}
