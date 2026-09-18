package com.seoulection.configuration.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 내부 API 관문. 여기서 지킬 것은 두 가지다 — <b>틀린 요청이 컨트롤러에 닿지 않는가</b>, 그리고
 * <b>내부 API 가 아닌 요청은 건드리지 않는가</b>(사용자 API 까지 막으면 서비스가 통째로 멈춘다).
 */
class ServiceKeyFilterTest {

    private static final String KEY = "test-service-key";
    private final ApiResponseErrorWriter errorWriter = new ApiResponseErrorWriter(new ObjectMapper());

    @Test
    @DisplayName("맞는 키 → 내부 API 통과")
    void correctKeyPasses() throws Exception {
        var result = run(new ServiceKeyFilter(KEY, errorWriter), "/internal/v1/users/notifiable", KEY);

        assertThat(result.reachedController()).isTrue();
    }

    @Test
    @DisplayName("🔴 키가 없거나 틀리면 403 ACCESS_DENIED — 컨트롤러에 닿지 않는다")
    void missingOrWrongKeyIsRejected() throws Exception {
        for (String provided : new String[] {null, "", "wrong-key", KEY + " "}) {
            var result = run(new ServiceKeyFilter(KEY, errorWriter), "/internal/v1/users/notifiable", provided);

            assertThat(result.reachedController()).as("요청 키=%s", provided).isFalse();
            assertThat(result.response().getStatus()).isEqualTo(403);
            // 본문은 컨트롤러가 검사하던 때(product·skin)와 같아야 한다 — 호출자가 두 경로를 구분하지 않는다.
            assertThat(result.response().getContentAsString())
                    .contains("\"code\":\"ACCESS_DENIED\"")
                    .doesNotContain(KEY);
        }
    }

    @Test
    @DisplayName("🔴 서버 키가 비어 있으면 빈 키를 보내도 거부한다 — 빈 값끼리 '일치'로 통과하면 안 된다")
    void blankServerKeyRejectsEverything() throws Exception {
        for (String serverKey : new String[] {null, ""}) {
            ServiceKeyFilter filter = new ServiceKeyFilter(serverKey, errorWriter);

            assertThat(run(filter, "/internal/v1/users/notifiable", "").reachedController()).isFalse();
            assertThat(run(filter, "/internal/v1/users/notifiable", null).reachedController()).isFalse();
        }
    }

    @Test
    @DisplayName("내부 API 가 아닌 경로는 키 없이도 통과 — 사용자 API 를 막으면 안 된다")
    void nonInternalPathsAreUntouched() throws Exception {
        ServiceKeyFilter filter = new ServiceKeyFilter(KEY, errorWriter);

        for (String path : new String[] {"/api/v1/users/me", "/api/v1/internal/x", "/internalfoo", "/"}) {
            assertThat(run(filter, path, null).reachedController()).as("경로=%s", path).isTrue();
        }
    }

    @Test
    @DisplayName("/internal 자체와 그 하위는 전부 잠긴다")
    void internalRootIsGuarded() throws Exception {
        ServiceKeyFilter filter = new ServiceKeyFilter(KEY, errorWriter);

        assertThat(run(filter, "/internal", null).reachedController()).isFalse();
        assertThat(run(filter, "/internal/admin/v1/anything", null).reachedController()).isFalse();
    }

    private Result run(ServiceKeyFilter filter, String path, String providedKey) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        if (providedKey != null) {
            request.addHeader(ServiceKeyFilter.HEADER, providedKey);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return new Result(chain.getRequest() != null, response);
    }

    private record Result(boolean reachedController, MockHttpServletResponse response) {
    }
}
