package com.seoulection.identity.outbox;

import com.seoulection.identity.TestcontainersConfiguration;
import com.seoulection.identity.auth.application.port.out.UserWithdrawalEvents;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 🔴 탈퇴(soft-delete)와 이벤트 기록은 한 트랜잭션이다 — 기록이 실패하면 탈퇴도 되돌아가야 한다.
 *
 * <p>안 그러면 "계정은 지워졌는데 다른 서비스는 영영 모른다"(개인정보 잔존)가 된다. 정상 경로 테스트로는 안 잡힌다 —
 * {@code @Transactional} 을 지워도 둘 다 성공하기 때문이다. 그래서 기록을 일부러 실패시킨다.
 * (별도 클래스인 이유: {@code @MockitoBean} 이 컨텍스트를 갈라서 같은 클래스에 두면 다른 테스트까지 가짜를 쓴다.)
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class WithdrawalOutboxAtomicityTest {

    private static final String PASSWORD = "pw123456";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean UserWithdrawalEvents withdrawalEvents;

    @Test
    @DisplayName("★ 이벤트 기록이 실패하면 탈퇴도 롤백된다 — 계정이 그대로 살아 있다")
    void failedEventRecordRollsBackWithdrawal() throws Exception {
        willThrow(new IllegalStateException("outbox down")).given(withdrawalEvents).recordWithdrawn(anyLong(), any());
        String email = "atomic-%s@b.com".formatted(System.nanoTime());
        signUp(email);
        JsonNode login = login(email);
        long userId = login.get("user").get("id").asLong();

        mockMvc.perform(delete("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + login.get("accessToken").asString()))
                .andExpect(status().is5xxServerError());

        Object deletedAt = jdbc.queryForObject("select deleted_at from users where id = ?", Object.class, userId);
        assertThat(deletedAt).as("이벤트를 못 남겼으면 탈퇴도 없던 일이어야 한다").isNull();
        login(email); // 여전히 로그인된다
    }

    private void signUp(String email) throws Exception {
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s","nickname":"원자성","ageOver14":true,"birthYear":1998}""".formatted(email, PASSWORD)))
                .andExpect(status().isOk());
    }

    private JsonNode login(String email) throws Exception {
        return objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}""".formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }
}
