package com.seoulection.user.presentation;

import com.seoulection.user.application.UserService;
import com.seoulection.user.application.dto.result.UserResult;
import com.seoulection.user.domain.exception.AuthException;
import com.seoulection.user.domain.exception.AuthException.Reason;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 회원가입·로그인 웹 계층 테스트. 상태코드 계약을 못박는다:
 * 성공 200(bare) / 검증 실패 400 / 자격증명 오류 401 / 이메일 중복 409.
 * UserService는 저장소(DB) 의존이 있어 {@code @MockitoBean}으로 스텁한다.
 */
@WebMvcTest(AuthController.class)
class AuthControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    UserService userService;

    @Test
    @DisplayName("회원가입 성공 시 사용자 정보를 반환한다(비밀번호 제외)")
    void signup_success() throws Exception {
        given(userService.signUp(any())).willReturn(new UserResult(1L, "a@b.com", "쿠키"));

        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"pw123456\",\"nickname\":\"쿠키\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.email").value("a@b.com"))
                .andExpect(jsonPath("$.nickname").value("쿠키"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @DisplayName("이메일이 비면 400 INVALID_INPUT (서비스 호출 전 검증에서 걸린다)")
    void signup_blankEmail_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\",\"password\":\"pw123456\",\"nickname\":\"쿠키\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("이메일 형식이 틀리면 400 INVALID_INPUT")
    void signup_malformedEmail_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"pw123456\",\"nickname\":\"쿠키\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("이미 사용 중인 이메일이면 409 DUPLICATE_EMAIL")
    void signup_duplicateEmail_returns409() throws Exception {
        given(userService.signUp(any()))
                .willThrow(new AuthException(Reason.DUPLICATE_EMAIL, "dup"));

        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"pw123456\",\"nickname\":\"쿠키\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_EMAIL"));
    }

    @Test
    @DisplayName("로그인 성공 시 사용자 정보를 반환한다")
    void login_success() throws Exception {
        given(userService.login(any())).willReturn(new UserResult(1L, "a@b.com", "쿠키"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"pw123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("a@b.com"));
    }

    @Test
    @DisplayName("자격증명이 틀리면 401 INVALID_CREDENTIALS (400 아님)")
    void login_badCredentials_returns401() throws Exception {
        given(userService.login(any()))
                .willThrow(new AuthException(Reason.INVALID_CREDENTIALS, "bad"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"));
    }
}
