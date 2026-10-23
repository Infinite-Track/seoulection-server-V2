package com.seoulection.gateway;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 경로 접두사가 <b>의도한 서비스</b>로 가는지 고정한다({@code contracts/gateway-routes.md} 의 표).
 *
 * <p>⚠️ 이 테스트는 "요청이 실제로 하류에 닿는가"가 아니라 <b>라우팅 표가 계약과 같은가</b>를 본다.
 * 하류를 띄우는 검증은 T028·T029(통합)의 몫이다.
 *
 * <p>🔴 <b>잘못 가는 것보다 무서운 것은 어디에도 안 가는 것이다</b> — 접두사를 빠뜨리면 그 경로는
 * 유효한 토큰에도 404 가 된다. 그래서 계약의 <b>모든</b> 접두사를 여기에 적는다.
 */
@SpringBootTest
class GatewayRoutingTest {

    @Autowired
    ApplicationContext context;

    @ParameterizedTest(name = "{0} → {1}")
    @DisplayName("계약의 모든 경로 접두사에 라우트가 존재한다")
    @CsvSource({
            "identity-auth,            /api/v1/auth/**",
            "identity-users,           /api/v1/users/**",
            "identity-legal,           /api/v1/legal/**",
            "monolith-skin,            /api/v1/skin/**",
            "monolith-demo-faces,      /api/v1/demo-faces",
            "monolith-survey,          /api/v1/survey/**",
            "monolith-product-likes,   /api/v1/product-likes/**",
            "monolith-products,        /api/v1/products/**",
            "monolith-recommendations, /api/v1/recommendations/**",
            "monolith-home,            /api/v1/home",
            "notification,             /api/v1/notifications/**",
    })
    void everyContractPrefixHasARoute(String routeId, String expectedPath) {
        assertThat(routeIds()).as("계약의 접두사에 대응하는 라우트가 없다").contains(routeId);
        // ⚠️ id 만 확인하면 접두사를 잘못 적어도 통과한다. 술어까지 봐야 계약이 고정된다.
        assertThat(predicateOf(routeId))
                .as("%s 의 경로 술어", routeId)
                .isEqualTo("Path=" + expectedPath);
    }

    @Test
    @DisplayName("⚠️ for-you 를 담은 추천 라우트가 /products/** 보다 먼저 선언돼 있다 — 순서가 바뀌면 상품 앱으로 가서 404 가 된다")
    void forYouRouteIsDeclaredBeforeProducts() {
        var ids = routeIds();
        assertThat(predicateOf("recommendation-requests")).contains("/api/v1/products/for-you");
        assertThat(ids.indexOf("recommendation-requests")).isLessThan(ids.indexOf("monolith-products"));
    }

    @Test
    @DisplayName("⚠️ /product-likes 라우트가 /products 보다 먼저 선언돼 있다 — 순서가 바뀌면 가려진다")
    void narrowerPrefixIsDeclaredFirst() {
        var ids = routeIds();
        assertThat(ids.indexOf("monolith-product-likes"))
                .as("/api/v1/product-likes/** 는 /api/v1/products/** 보다 위에 있어야 한다")
                .isLessThan(ids.indexOf("monolith-products"));
    }

    private java.util.List<String> routeIds() {
        return routes().keySet().stream().toList();
    }

    private String predicateOf(String routeId) {
        var env = context.getEnvironment();
        for (int i = 0; ; i++) {
            String id = env.getProperty("spring.cloud.gateway.server.webmvc.routes[%d].id".formatted(i));
            if (id == null) {
                return null;
            }
            if (id.equals(routeId)) {
                return env.getProperty(
                        "spring.cloud.gateway.server.webmvc.routes[%d].predicates[0]".formatted(i));
            }
        }
    }

    /** 설정에서 읽은 라우트 id → uri. 선언 순서를 유지한다. */
    private Map<String, String> routes() {
        var env = context.getEnvironment();
        var result = new java.util.LinkedHashMap<String, String>();
        for (int i = 0; ; i++) {
            String id = env.getProperty("spring.cloud.gateway.server.webmvc.routes[%d].id".formatted(i));
            if (id == null) {
                break;
            }
            result.put(id, env.getProperty("spring.cloud.gateway.server.webmvc.routes[%d].uri".formatted(i)));
        }
        return result;
    }
}
