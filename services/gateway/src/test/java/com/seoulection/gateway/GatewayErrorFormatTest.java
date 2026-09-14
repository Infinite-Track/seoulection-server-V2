package com.seoulection.gateway;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 게이트웨이가 <b>스스로 만드는</b> 오류의 형식을 고정한다(FR-003, T021·T022·T027).
 *
 * <p>🔴 <b>상태코드만 단언하면 이 테스트는 아무것도 지키지 못한다.</b> 401·404 는 형식이 깨져도
 * 그대로 나온다. 본문이 {@code ApiResponse} 인가, 헤더가 사유를 흘리지 않는가가 핵심이다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class GatewayErrorFormatTest {

    @Autowired
    MockMvc mockMvc;

    @Value("${jwt.secret}")
    String secret;

    /**
     * 🔴 <b>하류를 닿을 수 없는 주소로 고정한다.</b> 안 하면 라우트 기본값
     * ({@code ${GATEWAY_IDENTITY_URI:http://localhost:8083}})으로 흘러내려, 로컬 compose 를 띄워둔
     * 사람의 실행에서만 <b>진짜 identity 로 프록시된다.</b>
     *
     * <p>그러면 유효한 토큰이 게이트웨이를 통과하고도 하류가 401 을 주는데(테스트가 만든 토큰은
     * 실제 사용자·세대·시크릿이 맞을 리 없다), 그 401 본문은 게이트웨이 자신의 401 과
     * <b>바이트 단위로 같다</b> — 그렇게 만든 것이 이 시스템의 불변식이다(INV-4).
     * 즉 응답만 봐서는 <b>누가 막았는지 구분할 방법이 원리적으로 없다.</b>
     *
     * <p>⚠️ CI 는 그 포트에 아무것도 없어 초록불이다. <b>로컬에서만</b> 깨진다.
     * (2026-09-07, JDK 25 상향 중에 드러났다 — 하마터면 자바 버전 탓으로 오진할 뻔했다.)
     *
     * <p>⚠️ 이것은 스텁을 띄워 "도달했는가"를 보는 {@code GatewayProxyTest} 와 <b>목적이 정반대</b>다.
     * 여기서는 하류가 <b>없어야</b> 한다 — 게이트웨이가 토큰을 받아들였다는 유일한 증거가
     * "하류로 나가려 시도했다"이기 때문이다.
     */
    @DynamicPropertySource
    static void unreachableDownstreams(DynamicPropertyRegistry registry) {
        // ⚠️ 서비스별 변수(SKIN·PRODUCT·RECOMMENDATION)는 MONOLITH 로 폴백하지만, 셸에 export 돼 있으면
        //    그 값이 이긴다. 라우트에 새 변수를 추가하면 여기에도 추가할 것.
        // ⚠️ GATEWAY_NOTIFICATION_URI 는 MONOLITH 폴백조차 없다 — 빠뜨리면 기본값(localhost:8187)으로 가서
        //    로컬 compose 의 진짜 notification 에 닿는다.
        for (String key : new String[] {"GATEWAY_IDENTITY_URI", "GATEWAY_MONOLITH_URI",
                "GATEWAY_SKIN_URI", "GATEWAY_PRODUCT_URI", "GATEWAY_RECOMMENDATION_URI",
                "GATEWAY_NOTIFICATION_URI"}) {
            registry.add(key, () -> "http://127.0.0.1:1");
        }
    }

    @Test
    @DisplayName("서명이 틀린 토큰 → 401 이고 본문이 ApiResponse 형식이다")
    void badSignatureReturnsApiResponse() throws Exception {
        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + signedWith(
                                "wrong-secret-but-long-enough-for-hs256!!", Instant.now().plusSeconds(600))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.error.message").value("Please log in."))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
    }

    @Test
    @DisplayName("🔴 만료된 토큰은 거부된다 — 5분 과거로 서명한다(디코더가 60초 오차를 허용한다)")
    void expiredTokenIsRejected() throws Exception {
        // ⚠️ 만료를 1분 이내 과거로 잡으면 NimbusJwtDecoder 의 기본 시계 오차(60초)에 먹혀
        //    **통과해 버린다**(likely-mistakes #14b). 그래서 5분이다.
        Instant expired = Instant.now().minus(5, ChronoUnit.MINUTES);

        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + signedWith(secret, expired)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"))
                // 🔴 "Jwt expired at ..." 같은 사유가 헤더로 새면 안 된다.
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
    }

    @Test
    @DisplayName("유효한 토큰이면 만료 검사를 통과한다 — 거부 테스트만 있으면 '늘 거부'도 통과한다")
    void validTokenPassesVerification() throws Exception {
        // ⚠️ 이 테스트가 없으면 "모든 토큰을 거부하는" 구현도 위 두 테스트를 통과한다.
        //    라우팅 대상이 떠 있지 않으므로 401 이 아님만 본다.
        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + signedWith(secret, Instant.now().plusSeconds(600))))
                .andExpect(status().is(org.hamcrest.Matchers.not(401)));
    }

    @Test
    @DisplayName("어디에도 라우팅되지 않는 경로 → 토큰이 없으면 401 이다(기준 응답 그대로)")
    void unknownPathWithoutTokenIs401() throws Exception {
        // 🔴 이것을 404 로 "개선"하면 계약 위반이다(contracts/gateway-routes.md 검증 마지막 항목).
        //    분리 이전 실측이 401 이었고(baseline/index.tsv err_not_found), 기준 응답이 계약이다.
        //    바꾸려면 별도 결정으로 올리고 기준 응답을 다시 수집한다.
        mockMvc.perform(get("/api/v1/this-path-does-not-exist"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    /** {@code exp} 를 지정해 HS256 으로 서명한 토큰. */
    private String signedWith(String key, Instant expiresAt) throws Exception {
        var claims = new JWTClaimsSet.Builder()
                .subject("1")
                .issueTime(new Date())
                .expirationTime(Date.from(expiresAt))
                .build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(key.getBytes(UTF_8)));
        return jwt.serialize();
    }
}
