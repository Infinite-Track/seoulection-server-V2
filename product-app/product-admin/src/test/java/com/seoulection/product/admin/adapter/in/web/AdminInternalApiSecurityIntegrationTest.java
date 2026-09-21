package com.seoulection.product.admin.adapter.in.web;

import com.seoulection.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 어드민 서비스의 인증 경계 — 여는 것은 {@code /internal/admin/**} 뿐이고, 그마저 서비스 키가 있어야 한다.
 *
 * <p>{@code @SpringBootTest} 인 이유: 보안 경계는 슬라이스로 물으면 답을 신뢰할 수 없다(#11) — 실제 필터 체인이 떠야 한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminInternalApiSecurityIntegrationTest {

    private static final String KEY_HEADER = "X-Service-Key";

    @Autowired
    MockMvc mockMvc;

    @Value("${app.service-api-key}")
    String serviceKey;

    @Test
    @DisplayName("🔴 어드민 내부 API 는 서비스 키로만 열린다 — 예전엔 조회(GET)에 컨트롤러 검사가 빠져 키 없이 열려 있었다")
    void adminInternalApi_requiresServiceKey() throws Exception {
        mockMvc.perform(get("/internal/admin/v1/property-definitions"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/internal/admin/v1/property-definitions").header(KEY_HEADER, "wrong-key"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/internal/admin/v1/property-definitions").header(KEY_HEADER, serviceKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    @DisplayName("★ 어드민 경로가 아닌 것은 키가 있어도 열리지 않는다 — 이 서비스에는 사용자 API 가 없다(보호가 기본값)")
    void nothingElseIsOpen() throws Exception {
        mockMvc.perform(get("/internal/v1/products/created-after").header(KEY_HEADER, serviceKey))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isUnauthorized());
    }
}
