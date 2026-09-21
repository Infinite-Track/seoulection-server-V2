package com.seoulection.notification.admin;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.seoulection.notification.TestcontainersConfiguration;
import com.seoulection.notification.application.port.out.DeviceRegistrationRepository;
import com.seoulection.notification.domain.model.DevicePlatform;
import com.seoulection.notification.domain.model.DeviceRegistration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 관리자 기기 토큰 API({@code /internal/v1/admin/notifications/devices}, notification-admin)를 진짜 필터체인으로 부른다.
 *
 * <p>🔴 "403 이 나오나"만 보지 않는다 — 키가 맞으면 <b>실제로 저장소가 바뀌는지</b>, 키가 틀리면 <b>안 바뀌는지</b>를 본다.
 * 필터가 통째로 빠지면 403 이 아니라 201 이 나온다(#11).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminDeviceApiIntegrationTest {

    private static final String PATH = "/internal/v1/admin/notifications/devices";
    /** build.gradle.kts 의 테스트 환경변수와 같은 값. */
    private static final String SERVICE_KEY = "test-only-service-key";
    private static final String OPERATOR = "ops-kim";
    private static final long ALICE = 3001L;
    private static final long BOB = 3002L;

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired DeviceRegistrationRepository devices;

    @Value("${jwt.secret}")
    String secret;

    @BeforeEach
    void clean() {
        jdbcTemplate.execute("truncate table notification, device_registration, scan_checkpoint");
    }

    // ── 관문 ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("★ 서비스 키가 없으면 403 ACCESS_DENIED — 그리고 아무것도 저장되지 않는다")
    void noKey_isForbidden_andNothingStored() throws Exception {
        mockMvc.perform(registerRequest(ALICE, "tok-no-key").header("X-Admin-Operator", OPERATOR))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
        assertThat(activeTokens(ALICE)).isEmpty();
    }

    @Test
    @DisplayName("틀린 서비스 키는 403")
    void wrongKey_isForbidden() throws Exception {
        mockMvc.perform(registerRequest(ALICE, "tok-wrong").header("X-Service-Key", "nope").header("X-Admin-Operator", OPERATOR))
                .andExpect(status().isForbidden());
        assertThat(activeTokens(ALICE)).isEmpty();
    }

    @Test
    @DisplayName("🔴 유효한 사용자 토큰으로는 관리자 API 를 못 부른다 — 로그인 사용자가 남의 기기를 붙이는 경로가 없다")
    void userToken_withoutKey_isForbidden() throws Exception {
        mockMvc.perform(registerRequest(BOB, "tok-hijack")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ALICE))
                        .header("X-Admin-Operator", OPERATOR))
                .andExpect(status().isForbidden());
        assertThat(activeTokens(BOB)).isEmpty();
    }

    @Test
    @DisplayName("🔴 서비스 키는 사용자 API 를 열지 않는다 — 키만 있고 토큰이 없으면 여전히 401")
    void serviceKey_doesNotOpenUserApi() throws Exception {
        mockMvc.perform(get("/api/v1/notifications").header("X-Service-Key", SERVICE_KEY))
                .andExpect(status().isUnauthorized());
    }

    // ── 생성 ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("★ 키 + 운영자면 201 — 그 사용자의 활성 기기가 실제로 생긴다(토큰 원문은 응답에 없다)")
    void register_createsActiveDevice() throws Exception {
        admin(registerRequest(ALICE, "tok-alice-1"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.registrationId").isNumber())
                .andExpect(jsonPath("$.data.userId").value(ALICE))
                .andExpect(jsonPath("$.data.platform").value("IOS"))
                .andExpect(jsonPath("$.data.deviceToken").doesNotExist());

        assertThat(activeTokens(ALICE)).containsExactly("tok-alice-1");
    }

    @Test
    @DisplayName("운영자 헤더가 없으면 400 INVALID_INPUT(500 아님) — 저장되지 않는다")
    void register_withoutOperator_is400() throws Exception {
        mockMvc.perform(registerRequest(ALICE, "tok-anon").header("X-Service-Key", SERVICE_KEY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
        assertThat(activeTokens(ALICE)).isEmpty();
    }

    @Test
    @DisplayName("🔴 운영자 헤더에 제어 문자가 있으면 400 — 감사 로그에 가짜 줄을 끼워 넣지 못한다")
    void register_operatorWithControlChar_is400() throws Exception {
        mockMvc.perform(registerRequest(ALICE, "tok-forge")
                        .header("X-Service-Key", SERVICE_KEY)
                        .header("X-Admin-Operator", "ops\taction=DEVICE_REVOKE"))
                .andExpect(status().isBadRequest());
        assertThat(activeTokens(ALICE)).isEmpty();
    }

    @Test
    @DisplayName("모르는 플랫폼·userId 누락은 400 INVALID_INPUT(#2)")
    void register_invalidBody_is400() throws Exception {
        admin(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + ALICE + ",\"deviceToken\":\"t\",\"platform\":\"BLACKBERRY\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
        admin(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deviceToken\":\"t\",\"platform\":\"IOS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // ── 해제 ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("★ 해제하면 204 이고 발송 대상에서 빠진다. 다시 부르면 404 DEVICE_NOT_FOUND")
    void revoke_thenAgain_is404() throws Exception {
        devices.register(ALICE, new DeviceRegistration(null, ALICE, "tok-alice-2", DevicePlatform.ANDROID, null));

        admin(revokeRequest(ALICE, "tok-alice-2")).andExpect(status().isNoContent());
        assertThat(activeTokens(ALICE)).isEmpty();

        admin(revokeRequest(ALICE, "tok-alice-2"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("DEVICE_NOT_FOUND"));
    }

    @Test
    @DisplayName("🔴 userId 가 소유자와 다르면 404 이고 기기는 그대로 살아 있다 — 토큰만으로 지우지 않는다")
    void revoke_wrongOwner_keepsDevice() throws Exception {
        devices.register(ALICE, new DeviceRegistration(null, ALICE, "tok-alice-3", DevicePlatform.IOS, null));

        admin(revokeRequest(BOB, "tok-alice-3")).andExpect(status().isNotFound());
        assertThat(activeTokens(ALICE)).containsExactly("tok-alice-3");
    }

    @Test
    @DisplayName("서비스 키 없이 해제하면 403 — 기기는 그대로")
    void revoke_withoutKey_isForbidden() throws Exception {
        devices.register(ALICE, new DeviceRegistration(null, ALICE, "tok-alice-4", DevicePlatform.IOS, null));

        mockMvc.perform(revokeRequest(ALICE, "tok-alice-4").header("X-Admin-Operator", OPERATOR))
                .andExpect(status().isForbidden());
        assertThat(activeTokens(ALICE)).containsExactly("tok-alice-4");
    }

    // ── helpers ─────────────────────────────────────────────────────────────

    private ResultActions admin(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header("X-Service-Key", SERVICE_KEY).header("X-Admin-Operator", OPERATOR));
    }

    private MockHttpServletRequestBuilder registerRequest(long userId, String token) {
        return post(PATH).contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":" + userId + ",\"deviceToken\":\"" + token + "\",\"platform\":\"IOS\"}");
    }

    private MockHttpServletRequestBuilder revokeRequest(long userId, String token) {
        return delete(PATH).contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":" + userId + ",\"deviceToken\":\"" + token + "\"}");
    }

    private List<String> activeTokens(long userId) {
        return devices.activeOf(userId).stream().map(DeviceRegistration::deviceToken).toList();
    }

    private String bearer(long userId) {
        var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .subject(String.valueOf(userId)).issuedAt(now).expiresAt(now.plusSeconds(600))
                .id(UUID.randomUUID().toString()).claim("gen", 0L).build();
        return "Bearer " + encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
