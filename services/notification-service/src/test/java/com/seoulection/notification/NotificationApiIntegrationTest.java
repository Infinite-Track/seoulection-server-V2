package com.seoulection.notification;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.seoulection.notification.domain.model.DeviceRegistration;
import com.seoulection.notification.domain.model.Notification;
import com.seoulection.notification.domain.model.NotificationTargetType;
import com.seoulection.notification.domain.model.NotificationType;
import com.seoulection.notification.application.port.out.DeviceRegistrationRepository;
import com.seoulection.notification.application.port.out.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 공개 API(게이트웨이 {@code /api/v1/notifications/**} 로 들어오는 것)를 <b>진짜 필터체인</b>으로 부른다.
 *
 * <p>슬라이스가 아니라 {@code @SpringBootTest} 인 이유: Boot 4 의 {@code @WebMvcTest} 는 Security 자동설정을
 * 안 불러와 인증 테스트가 조용히 통과한다(#11).
 *
 * <p>🔴 <b>토큰 모드</b>다 — 게이트웨이가 신원 헤더를 주지 않으므로 이 서비스가 토큰을 직접 검증한다(설계 결정 D2).
 * 그래서 "토큰 없으면 401" 만이 아니라 <b>"유효 토큰이면 200"</b> 을 함께 본다. 인증이 통째로 빠지면 401 이 아니라
 * 200 이 나오고, 반대로 모드를 잘못 잡으면(header) 유효 토큰도 401 이 된다 — 한쪽만 보면 둘 중 하나를 놓친다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class NotificationApiIntegrationTest {

    private static final long ALICE = 2001L;
    private static final long BOB = 2002L;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    NotificationRepository notifications;

    @Autowired
    DeviceRegistrationRepository devices;

    /** 테스트 태스크가 환경변수로 준다(루트 build.gradle.kts). 운영 키 아님. */
    @Value("${jwt.secret}")
    String secret;

    /** 🔴 실제 커밋이 필요한 테스트와 컨테이너를 공유하므로 롤백이 아니라 비운다(#34). */
    @BeforeEach
    void clean() {
        jdbcTemplate.execute("truncate table notification, device_registration, scan_checkpoint");
        redis.delete(List.of("user:" + ALICE + ":tokenGen", "user:" + BOB + ":tokenGen"));
    }

    // ── 인증 경계 ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("★ 토큰 없이는 401 — 본문은 ApiResponse, 실패 사유를 헤더로 흘리지 않는다")
    void noToken_isRejected() throws Exception {
        mockMvc.perform(get("/api/v1/notifications"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
    }

    @Test
    @DisplayName("★ 유효 토큰이면 200 — 토큰 모드가 실제로 걸려 있다(401 만 보면 인증이 통째로 빠진 것도, 모드 오설정도 못 가른다)")
    void validToken_isAccepted() throws Exception {
        mockMvc.perform(get("/api/v1/notifications").header(HttpHeaders.AUTHORIZATION, bearer(ALICE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    @DisplayName("다른 키로 서명한 토큰은 401 — 서명을 실제로 검증한다")
    void forgedToken_isRejected() throws Exception {
        String forged = tokenFor(ALICE, 0, "another-secret-that-is-at-least-32-bytes-long!!", UUID.randomUUID().toString());

        mockMvc.perform(get("/api/v1/notifications").header(HttpHeaders.AUTHORIZATION, "Bearer " + forged))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("★ 로그아웃(블랙리스트)·세대 무효화된 토큰은 401 — 게이트웨이는 서명·만료만 보므로 여기가 막아야 한다")
    void revokedOrOldGenerationToken_isRejected() throws Exception {
        String jti = UUID.randomUUID().toString();
        String token = tokenFor(ALICE, 0, secret, jti);
        mockMvc.perform(get("/api/v1/notifications").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        // 로그아웃 — identity 가 쓰는 것과 같은 키에 기록한다.
        redis.opsForValue().set("blacklist:" + jti, "1", Duration.ofMinutes(5));
        mockMvc.perform(get("/api/v1/notifications").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());

        // 비밀번호 변경·승격 — 세대가 올라가면 옛 세대 토큰은 전부 죽는다.
        String bobToken = bearer(BOB);
        mockMvc.perform(get("/api/v1/notifications").header(HttpHeaders.AUTHORIZATION, bobToken))
                .andExpect(status().isOk());
        redis.opsForValue().increment("user:" + BOB + ":tokenGen");
        mockMvc.perform(get("/api/v1/notifications").header(HttpHeaders.AUTHORIZATION, bobToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("알림 API 는 전부 보호된다 — 기기 등록·해제·읽음도 토큰 없이 401")
    void everyEndpoint_requiresToken() throws Exception {
        for (MockHttpServletRequestBuilder request : List.of(
                post("/api/v1/notifications/devices").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deviceToken\":\"t\",\"platform\":\"IOS\"}"),
                delete("/api/v1/notifications/devices").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deviceToken\":\"t\"}"),
                patch("/api/v1/notifications/1/read"))) {
            mockMvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
        }
    }

    // ── 알림 목록 ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("목록은 내 것만, 이동 대상(targetType·targetId 문자열)을 함께 준다 — 남의 알림은 읽음 처리 404")
    void list_returnsOnlyMine_withStringTarget() throws Exception {
        notifications.saveAllIfNew(List.of(
                Notification.pending(ALICE, NotificationType.NEW_PRODUCTS, "new-products:k1",
                        "새 상품이 등록됐어요", "브랜드 세럼", NotificationTargetType.PRODUCT_DETAIL, "prd-77"),
                Notification.pending(BOB, NotificationType.NEW_PRODUCTS, "new-products:k1",
                        "새 상품이 등록됐어요", "브랜드 세럼", NotificationTargetType.PRODUCT_DETAIL, "prd-77")));
        Long bobsId = notifications.findByUser(BOB, 10).getFirst().id();

        mockMvc.perform(get("/api/v1/notifications").header(HttpHeaders.AUTHORIZATION, bearer(ALICE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].targetType").value("PRODUCT_DETAIL"))
                .andExpect(jsonPath("$.data[0].targetId").value("prd-77"))
                .andExpect(jsonPath("$.data[0].read").value(false))
                .andExpect(jsonPath("$.data[0].eventKey").doesNotExist());

        mockMvc.perform(patch("/api/v1/notifications/{id}/read", bobsId).header(HttpHeaders.AUTHORIZATION, bearer(ALICE)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOTIFICATION_NOT_FOUND"));
        assertThat(notifications.findByUser(BOB, 10).getFirst().isRead()).isFalse();
    }

    // ── 기기 해제 ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("★ 내 기기 해제 → 이후 발송 대상에서 빠진다. 다시 불러도 204(멱등)")
    void unregister_ownDevice_revokes() throws Exception {
        register(ALICE, "alice-phone");
        assertThat(activeTokens(ALICE)).containsExactly("alice-phone");

        unregister(ALICE, "alice-phone").andExpect(status().isNoContent());
        assertThat(activeTokens(ALICE)).isEmpty();
        // 지우지 않고 해제 시각을 남긴다
        assertThat(jdbcTemplate.queryForObject(
                "select revoked_at is not null from device_registration where device_token = 'alice-phone'", Boolean.class))
                .isTrue();

        unregister(ALICE, "alice-phone").andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("🔴 남의 기기 토큰으로 해제해도 204 이지만 아무 일도 없다 — 존재 여부도, 해제 능력도 주지 않는다")
    void unregister_othersDevice_isNoOp() throws Exception {
        register(ALICE, "alice-phone");

        unregister(BOB, "alice-phone").andExpect(status().isNoContent());
        unregister(BOB, "no-such-token").andExpect(status().isNoContent());

        assertThat(activeTokens(ALICE)).containsExactly("alice-phone");
    }

    @Test
    @DisplayName("해제 요청의 토큰이 비었거나 본문이 없으면 400 INVALID_INPUT — 500 으로 새지 않는다(#2)")
    void unregister_invalidBody_is400() throws Exception {
        unregister(ALICE, "  ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        mockMvc.perform(delete("/api/v1/notifications/devices").header(HttpHeaders.AUTHORIZATION, bearer(ALICE)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("컬럼보다 긴 기기 토큰은 400 — DB 에서 터져 500 이 되지 않는다")
    void register_tooLongToken_is400() throws Exception {
        mockMvc.perform(post("/api/v1/notifications/devices")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ALICE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deviceToken\":\"" + "x".repeat(513) + "\",\"platform\":\"IOS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private void register(long userId, String deviceToken) throws Exception {
        mockMvc.perform(post("/api/v1/notifications/devices")
                        .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deviceToken\":\"" + deviceToken + "\",\"platform\":\"IOS\"}"))
                .andExpect(status().isNoContent());
    }

    private org.springframework.test.web.servlet.ResultActions unregister(long userId, String deviceToken) throws Exception {
        return mockMvc.perform(delete("/api/v1/notifications/devices")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"deviceToken\":\"" + deviceToken + "\"}"));
    }

    private List<String> activeTokens(long userId) {
        return devices.activeOf(userId).stream().map(DeviceRegistration::deviceToken).toList();
    }

    private String bearer(long userId) {
        return "Bearer " + tokenFor(userId, 0, secret, UUID.randomUUID().toString());
    }

    /**
     * identity({@code NimbusTokenIssuer})가 발급하는 것과 같은 모양의 액세스 토큰.
     * {@code sub}=userId, {@code jti}, {@code gen}(세대 — Redis 키가 없으면 현재 세대는 0), 10분 뒤 만료.
     */
    private static String tokenFor(long userId, long generation, String signingSecret, String jti) {
        var key = new SecretKeySpec(signingSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(String.valueOf(userId))
                .claim("jti", jti)
                .claim("gen", generation)
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofMinutes(10)))
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
