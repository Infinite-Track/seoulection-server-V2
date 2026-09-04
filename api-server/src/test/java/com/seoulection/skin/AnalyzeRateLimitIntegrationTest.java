package com.seoulection.skin;

import com.jayway.jsonpath.JsonPath;
import com.seoulection.TestcontainersConfiguration;
import com.seoulection.skin.application.ConsentGate;
import com.seoulection.support.IdentityFixture;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static com.seoulection.support.IdentityFixture.asUser;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 유료 외부 분석 API를 지키는 <b>실제 방어선</b>이 엔드포인트에 걸려 있는지 본다.
 *
 * <p>단위 테스트({@code RedisRateLimiterTest})는 카운터가 센다는 것만 증명한다. 그 카운터를
 * <b>분석 경로에 실제로 연결했는지</b>는 별개 문제다 — 서비스에서 호출 한 줄을 빠뜨려도 단위 테스트는
 * 전부 초록이고, 그 상태로 배포하면 방어가 0인 채 "구현했다"가 된다.
 *
 * <p>분석은 로그인 필수라 키를 {@code userId}로 잡으면 "1인당"이 정확히 강제된다 —
 * 신원 없이 부를 수 있는 경로가 아예 없으므로 우회 수단이 없다.
 * (경계 자체는 {@code MemberOnlyAnalysisBoundaryTest}가 지킨다.)
 */
@SpringBootTest(properties = "app.auth.mode=header")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AnalyzeRateLimitIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbcTemplate;

    /**
     * 동의 확인은 identity 의 책임이라 여기서는 통과시킨다(기본 mock = 아무것도 안 함).
     * 그 계약 자체는 {@code contracts/internal-consent.md} 와 identity 쪽 테스트가 지킨다.
     */
    @MockitoBean
    ConsentGate consentGate;

    @Test
    @DisplayName("★ 7일에 2회 — 3회째는 429이고 Retry-After가 붙는다")
    void analysis_isLimitedPerUser() throws Exception {
        long userId = newUser();

        analyze(userId).andExpect(status().isOk());
        analyze(userId).andExpect(status().isOk());

        var blocked = analyze(userId)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"))
                .andReturn();

        // 429만 주고 언제 풀리는지 안 알려주면 클라이언트는 계속 두드리는 수밖에 없다.
        String retryAfter = blocked.getResponse().getHeader(HttpHeaders.RETRY_AFTER);
        assertThat(retryAfter).isNotNull();
        assertThat(Long.parseLong(retryAfter)).isPositive();
    }

    @Test
    @DisplayName("★ 한도는 사용자별이다 — 다른 계정이 앞사람의 소진에 막히면 안 된다")
    void quota_isPerUserNotGlobal() throws Exception {
        long exhausted = newUser();
        analyze(exhausted).andExpect(status().isOk());
        analyze(exhausted).andExpect(status().isOk());
        analyze(exhausted).andExpect(status().isTooManyRequests());

        // 키를 userId가 아니라 고정 문자열로 잡는 실수를 하면 여기서 걸린다.
        analyze(newUser()).andExpect(status().isOk());
    }

    private ResultActions analyze(long userId) throws Exception {
        MockMultipartFile image = new MockMultipartFile(
                "image", "selfie.jpg", MediaType.IMAGE_JPEG_VALUE, "fake-jpeg-bytes".getBytes());
        return mockMvc.perform(multipart("/api/v1/skin/analyze").file(image)
                .with(asUser(userId)));
    }

    /** 가입 API 는 identity 로 갔다 — 사용자 행을 직접 넣는다(IdentityFixture javadoc). */
    private long newUser() {
        return IdentityFixture.createUser(jdbcTemplate, "ratelimit");
    }
}
