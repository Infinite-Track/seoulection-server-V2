package com.seoulection.support;

import com.seoulection.configuration.security.AuthenticationHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;

/** Product DB에 사용자 행을 만들지 않고 외부 사용자 ID와 인증 헤더를 제공한다. */
public final class IdentityFixture {

    private IdentityFixture() {
    }

    public static long createUser(JdbcTemplate jdbc, String tag) {
        // Product DB has no users table: identity is supplied by the trusted gateway.
        return IDS.incrementAndGet();
    }

    private static final java.util.concurrent.atomic.AtomicLong IDS =
            new java.util.concurrent.atomic.AtomicLong(1000);

    /**
     * 게이트웨이가 붙였을 신원 헤더를 요청에 넣는다.
     *
     * <p>세 개를 모두 넣는다 — 하나라도 빠지면 필터가 주체를 만들지 않는다(의도된 동작).
     */
    public static RequestPostProcessor asUser(long userId) {
        return request -> {
            request.addHeader(AuthenticationHeaders.USER_ID, String.valueOf(userId));
            request.addHeader(AuthenticationHeaders.TOKEN_ID, "test-token-" + userId);
            request.addHeader(AuthenticationHeaders.TOKEN_EXPIRES_AT,
                    String.valueOf(Instant.now().plusSeconds(1800).getEpochSecond()));
            return request;
        };
    }
}
