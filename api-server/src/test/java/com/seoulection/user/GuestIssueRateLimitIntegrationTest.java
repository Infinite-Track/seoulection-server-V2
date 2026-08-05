package com.seoulection.user;

import com.seoulection.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 게스트 토큰 <b>발급</b>의 IP 기준 제한.
 *
 * <p><b>왜 분석 한도와 따로 검증하나:</b> 게스트의 분석 한도는 {@code userId} 기준인데 게스트는 토큰마다
 * {@code userId}가 새로 생긴다 — 즉 <b>발급을 막지 않으면 분석 한도는 우회된다</b>(토큰을 새로 받으면
 * 카운터도 0부터). 이 둘은 한 쌍으로만 방어가 성립하므로 각각 따로 지켜야 한다.
 *
 * <p><b>전용 클래스인 이유:</b> 이 테스트는 IP 버킷을 의도적으로 소진시킨다. 같은 클래스에 다른 테스트를
 * 두면 그것들이 엉뚱하게 429를 받는다(실제로 그렇게 깨뜨려 봤다 — 같은 Redis·같은 {@code 127.0.0.1}을
 * 공유한다). 한도를 2로 낮춰 잡아 소진 비용도 없앤다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = {
        "auth.guest.rate-limit.limit=2",
        "auth.guest.rate-limit.window=10m"
})
class GuestIssueRateLimitIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    @DisplayName("★ 한도까지만 게스트 토큰을 내주고, 넘으면 429 + Retry-After")
    void guestIssuance_isLimitedByIp() throws Exception {
        mockMvc.perform(post("/api/v1/auth/guest")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/guest")).andExpect(status().isOk());

        var blocked = mockMvc.perform(post("/api/v1/auth/guest"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"))
                // 필터 구역이 아니라 컨트롤러까지 도달한 예외라 GlobalExceptionHandler가 ApiResponse로 감싼다.
                .andExpect(jsonPath("$.success").value(false))
                .andReturn();

        String retryAfter = blocked.getResponse().getHeader(HttpHeaders.RETRY_AFTER);
        assertThat(retryAfter).isNotNull();
        assertThat(Long.parseLong(retryAfter)).isPositive();
    }
}
