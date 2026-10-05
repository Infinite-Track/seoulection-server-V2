package com.seoulection.identity.auth.adapter.in.web;

import com.seoulection.configuration.security.UnauthenticatedException;
import com.seoulection.configuration.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.configuration.security.ApiResponseErrorWriter;
import com.seoulection.configuration.security.JwtAuthenticationFilter;
import com.seoulection.identity.config.IdentitySecurityConfig;
import com.seoulection.configuration.security.TokenVerifier;
import com.seoulection.identity.auth.application.service.AuthService;
import com.seoulection.identity.auth.application.service.AccountService;
import com.seoulection.identity.auth.application.dto.result.LoginResult;
import com.seoulection.identity.auth.application.dto.result.UserResult;
import com.seoulection.identity.auth.domain.exception.AuthException;
import com.seoulection.identity.auth.domain.exception.AuthException.Reason;
import com.seoulection.identity.auth.domain.model.IssuedToken;
import com.seoulection.identity.auth.domain.model.TokenPair;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 회원가입·로그인 웹 계층 테스트. 상태코드 계약을 못박는다:
 * 성공 200(bare) / 검증 실패 400 / 자격증명 오류 401 / 이메일 중복 409.
 *
 * <p><b>⚠️ Boot 4의 {@code @WebMvcTest}는 Security 자동설정을 하나도 불러오지 않는다.</b>
 * 그냥 두면 이 테스트들이 "Security가 없는 세계"에서 통과해 버린다(회원가입·로그인이 공개인지도 검증 못 함).
 * 그래서 필터체인과 Boot의 security 자동설정을 <b>명시적으로</b> 끌어온다.
 * (likely-mistakes #11 / .dev/learnings/boot4-security-slice-silent-pass.md)
 */
@WebMvcTest(AuthController.class)
@Import({IdentitySecurityConfig.class, JwtAuthenticationFilter.class,
        ApiResponseAuthenticationEntryPoint.class, ApiResponseErrorWriter.class})
@ImportAutoConfiguration({SecurityAutoConfiguration.class, SecurityFilterAutoConfiguration.class})
class AuthControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    AccountService accountService;

    @MockitoBean
    AuthService authService;

    /** 필터가 의존하는 포트. 이 테스트는 토큰을 쓰지 않으므로 스텁 없이 빈 존재만으로 충분하다. */
    @MockitoBean
    TokenVerifier tokenVerifier;

    @Test
    @DisplayName("회원가입은 토큰 없이 호출할 수 있다 (공개 엔드포인트)")
    void signup_success() throws Exception {
        given(accountService.signUp(any())).willReturn(new UserResult(1L, "a@b.com", "쿠키", 1998));

        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"pw123456\",\"nickname\":\"쿠키\",\"ageOver14\":true,\"birthYear\":1998}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.email").value("a@b.com"))
                .andExpect(jsonPath("$.nickname").value("쿠키"))
                .andExpect(jsonPath("$.birthYear").value(1998))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @DisplayName("이메일이 비면 400 INVALID_INPUT (서비스 호출 전 검증에서 걸린다)")
    void signup_blankEmail_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\",\"password\":\"pw123456\",\"nickname\":\"쿠키\",\"ageOver14\":true,\"birthYear\":1998}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("이메일 형식이 틀리면 400 INVALID_INPUT")
    void signup_malformedEmail_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"pw123456\",\"nickname\":\"쿠키\",\"ageOver14\":true,\"birthYear\":1998}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("만 14세 확인을 거부하면(false) 400 INVALID_INPUT — 서비스까지 가지 않는다")
    void signup_ageNotConfirmed_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"pw123456\",\"nickname\":\"쿠키\",\"ageOver14\":false,\"birthYear\":1998}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.message").value("You must be 14 or older to sign up."));

        then(accountService).shouldHaveNoInteractions();
    }

    /**
     * ⚠️ 이 테스트가 이 기능에서 <b>가장 중요하다.</b>
     *
     * <p>{@code @AssertTrue}는 Bean Validation 규약상 <b>null을 valid로 통과시킨다.</b>
     * {@code @NotNull}을 빠뜨리면 필드를 아예 안 보낸 요청이 그대로 가입에 성공하는데,
     * 화면에서는 체크박스가 강제되니 <b>정상으로 보이고 API 직접 호출로만 뚫린다.</b>
     * false 케이스만 테스트하면 이 구멍을 절대 못 잡는다.
     */
    @Test
    @DisplayName("만 14세 필드를 아예 안 보내면 400 — @AssertTrue는 null을 통과시키므로 @NotNull이 있어야 한다")
    void signup_ageFieldOmitted_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"pw123456\",\"nickname\":\"쿠키\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        then(accountService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("출생연도를 아예 안 보내면 400 — @NotNull이 없으면 래퍼 Integer가 null로 통과한다")
    void signup_birthYearOmitted_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"pw123456\",\"nickname\":\"쿠키\",\"ageOver14\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        then(accountService).shouldHaveNoInteractions();
    }

    /**
     * 상한은 {@code @Max} 상수가 아니라 {@code SignUpCommand}가 매번 계산한다. 그래서 기대값도
     * <b>하드코딩하지 않고</b> 현재 연도에서 만든다 — 상수로 적으면 해가 바뀔 때 테스트가 먼저 거짓이 된다.
     */
    @Test
    @DisplayName("만 14세 미만인 출생연도면 400 — ageOver14=true와 모순되는 값은 거부한다")
    void signup_birthYearTooRecent_returns400() throws Exception {
        int tooYoung = java.time.Year.now().getValue() - 13;

        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"pw123456\",\"nickname\":\"쿠키\","
                                + "\"ageOver14\":true,\"birthYear\":" + tooYoung + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.message").value("Please enter a valid birth year."));
    }

    @Test
    @DisplayName("출생연도가 1900년보다 이르면 400 (손상된 값 방어)")
    void signup_birthYearTooOld_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"pw123456\",\"nickname\":\"쿠키\","
                                + "\"ageOver14\":true,\"birthYear\":1899}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        then(accountService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("애플 로그인은 공개 엔드포인트이고 SIGNUP_INFO_REQUIRED 를 400 으로 그대로 전달한다")
    void apple_isPublicAndPreservesSignupChallenge() throws Exception {
        given(authService.loginWithApple(any()))
                .willThrow(new AuthException(Reason.SIGNUP_INFO_REQUIRED, "signup required"));

        mockMvc.perform(post("/api/v1/auth/apple")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"apple-token\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("SIGNUP_INFO_REQUIRED"));
    }

    @Test
    @DisplayName("애플 로그인 응답은 /auth/login 과 같은 모양이고 appleAccount 를 싣는다")
    void apple_returnsTokensWithAppleFlag() throws Exception {
        Instant expiresAt = Instant.now().plus(30, ChronoUnit.MINUTES);
        given(authService.loginWithApple(any())).willReturn(new LoginResult(
                new UserResult(1L, "relay@privaterelay.appleid.com", "Member", 2000, true),
                new TokenPair(
                        new IssuedToken("access-token-value", expiresAt),
                        new IssuedToken("refresh-token-value", expiresAt.plus(14, ChronoUnit.DAYS)))));

        mockMvc.perform(post("/api/v1/auth/apple")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"apple-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.appleAccount").value(true))
                .andExpect(jsonPath("$.accessToken").value("access-token-value"));
    }

    @Test
    @DisplayName("애플 로그인 — 빈 토큰·만 14세 미만(false)은 서비스에 닿기 전에 400")
    void apple_rejectsBlankTokenAndUnderage() throws Exception {
        for (String body : java.util.List.of("{\"idToken\":\"\"}", "{\"idToken\":\"t\",\"ageOver14\":false}")) {
            mockMvc.perform(post("/api/v1/auth/apple").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        then(authService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("이미 사용 중인 이메일이면 409 DUPLICATE_EMAIL")
    void signup_duplicateEmail_returns409() throws Exception {
        given(accountService.signUp(any()))
                .willThrow(new AuthException(Reason.DUPLICATE_EMAIL, "dup"));

        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"pw123456\",\"nickname\":\"쿠키\",\"ageOver14\":true,\"birthYear\":1998}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_EMAIL"));
    }

    @Test
    @DisplayName("로그인 성공 시 사용자 정보와 함께 액세스·리프레시 토큰을 반환한다")
    void login_returnsTokens() throws Exception {
        Instant expiresAt = Instant.now().plus(30, ChronoUnit.MINUTES);
        given(authService.login(any())).willReturn(new LoginResult(
                new UserResult(1L, "a@b.com", "쿠키", 1998),
                new TokenPair(
                        new IssuedToken("access-token-value", expiresAt),
                        new IssuedToken("refresh-token-value", expiresAt.plus(14, ChronoUnit.DAYS)))));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"pw123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value("a@b.com"))
                .andExpect(jsonPath("$.accessToken").value("access-token-value"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-token-value"))
                .andExpect(jsonPath("$.accessTokenExpiresAt").isNotEmpty())
                // 로그인 상태는 토큰에만 있다 — 서버가 세션 쿠키를 심으면 무상태가 아니다(FR-023).
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    @DisplayName("자격증명이 틀리면 401 INVALID_CREDENTIALS (토큰이 발급되지 않는다)")
    void login_badCredentials_returns401() throws Exception {
        given(authService.login(any()))
                .willThrow(new AuthException(Reason.INVALID_CREDENTIALS, "bad"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
    }

    @Test
    @DisplayName("갱신은 토큰 없이 호출 가능하고(공개), 새 액세스 + 새 리프레시를 돌려준다 (회전)")
    void refresh_rotatesBothTokens() throws Exception {
        Instant expiresAt = Instant.now().plus(30, ChronoUnit.MINUTES);
        given(authService.refresh(any())).willReturn(new TokenPair(
                new IssuedToken("new-access", expiresAt),
                new IssuedToken("new-refresh", expiresAt.plus(14, ChronoUnit.DAYS))));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"old-refresh\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("new-access"))
                // 리프레시도 함께 교체된다 — 이전 것은 죽었으므로 클라이언트가 반드시 갈아끼워야 한다.
                .andExpect(jsonPath("$.refreshToken").value("new-refresh"));
    }

    @Test
    @DisplayName("이미 쓴/위조된/만료된 리프레시는 전부 같은 401 (사유를 구분하지 않는다)")
    void refresh_invalidToken_returns401() throws Exception {
        given(authService.refresh(any()))
                .willThrow(new UnauthenticatedException("Please log in."));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"already-rotated\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
    }
}
