package com.seoulection.support;

import com.seoulection.configuration.security.AuthenticationHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.sql.Timestamp;
import java.time.Instant;

/**
 * 테스트가 <b>사용자를 준비하고 신원을 주입</b>하는 픽스처.
 *
 * <p><b>왜 이런 게 필요한가:</b> 006 분리로 가입·로그인이 identity 서비스로 갔다. 이 서비스는
 * 사용자를 만들 수단이 없고, 앞으로도 갖지 않는다 — 그게 서비스 분리의 요점이다.
 * 그런데 설문·좋아요·리포트는 {@code user_id} 를 가지므로 <b>사용자 행은 존재해야</b> 한다.
 *
 * <p>그래서 데이터는 JDBC 로 직접 넣고, 신원은 <b>게이트웨이가 붙일 헤더와 같은 형태</b>로 주입한다
 * ({@code app.auth.mode=header}). 운영에서 이 서비스가 실제로 받게 될 모양과 같다.
 *
 * <p>⚠️ <b>가입 흐름 자체는 이 테스트들이 더 이상 보증하지 않는다.</b> 그건 identity 쪽
 * {@code AuthFlowIntegrationTest} 의 몫이다 — 책임이 서비스별로 갈린 것이지 사라진 게 아니다.
 *
 * <p>🔴 <b>저장소가 실제로 분리되면(T042 이후) 이 방법은 통하지 않는다.</b> 그때 {@code users} 는
 * identity 저장소에 있고 이 서비스의 {@code JdbcTemplate} 으로는 닿지 않는다.
 * → 그 시점에 end-to-end 검증으로 승격해야 한다(작업 로그 2026-09-01 §6).
 */
public final class IdentityFixture {

    private IdentityFixture() {
    }

    /**
     * 사용자 행을 직접 넣고 PK 를 돌려준다.
     *
     * <p>⚠️ 비밀번호는 로그인에 쓰이지 않는다(로그인은 identity 가 한다). 컬럼이 {@code not null} 이라 채울 뿐이다.
     */
    public static long createUser(JdbcTemplate jdbc, String tag) {
        String email = "%s-%d@test.local".formatted(tag, System.nanoTime());
        return jdbc.queryForObject("""
                insert into users (email, password, nickname, created_at, age_confirmed_at, birth_year)
                values (?, ?, ?, ?, ?, ?)
                returning id
                """, Long.class, email, "not-used-for-login", tag,
                // ⚠️ Instant 를 JDBC 파라미터로 직접 넘기면 "bad SQL grammar" 가 난다 — Timestamp 로 준다.
                Timestamp.from(Instant.now()), Timestamp.from(Instant.now()), 1998);
    }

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
