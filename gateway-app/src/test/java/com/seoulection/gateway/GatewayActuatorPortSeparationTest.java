package com.seoulection.gateway;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * actuator 가 <b>관리 포트에서만</b> 열리는지 두 방향 모두 본다 — product-app 의 ActuatorPortSeparationTest 와 같은 이유다.
 *
 * <ul>
 *   <li>"앱 포트에서 막히나"만 보면 관리 포트에서도 안 열린 상태가 통과한다 → Prometheus 가 아무것도 못 긁는다.</li>
 *   <li>"관리 포트에서 열리나"만 보면 앱 포트에도 열린 상태가 통과한다 → ALB 를 통해 인터넷에 지표가 나간다.</li>
 * </ul>
 *
 * <p>{@code @SpringBootTest(MOCK)} 로는 포트가 없어 성립하지 않는다 — 여기서만 {@code RANDOM_PORT} 로 커넥터 둘을 띄운다.
 * 앱 포트 요청은 토큰 없이 보내므로 Redis 에 닿지 않는다(TestcontainersConfiguration 을 import 하지 않는다).
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "management.server.port=0"
)
class GatewayActuatorPortSeparationTest {

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @LocalServerPort
    int appPort;

    @LocalManagementPort
    int managementPort;

    @Test
    @DisplayName("★ 두 포트는 실제로 다르다 — 같으면 관리 체인의 permitAll 이 전 경로에 걸린다")
    void ports_areSeparated() {
        assertThat(managementPort).isNotEqualTo(appPort);
    }

    @Test
    @DisplayName("★ 관리 포트에서 JVM·Tomcat 지표가 실제로 나온다 — OOM 분석에 쓰는 지표다")
    void prometheus_isServedOnManagementPort() throws Exception {
        HttpResponse<String> response = get(managementPort, "/actuator/prometheus");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .contains("jvm_memory_used_bytes")
                .contains("jvm_threads_live_threads")
                .contains("tomcat_threads_config_max_threads")
                .contains("application=\"gateway\"");
    }

    @Test
    @DisplayName("★ 앱 포트(ALB 뒤)에서는 actuator 가 200 을 주지 않는다")
    void actuator_isNotServedOnApplicationPort() throws Exception {
        for (String path : new String[]{
                "/actuator/prometheus", "/actuator/health", "/actuator/health/liveness", "/actuator"}) {
            assertThat(get(appPort, path).statusCode())
                    .as("앱 포트의 %s", path)
                    .isNotEqualTo(200);
        }
    }

    @Test
    @DisplayName("노출하지 않은 엔드포인트는 관리 포트에서도 닫혀 있다 — env·configprops 는 JWT_SECRET 을 싣는다")
    void unexposedEndpoints_stayClosedEvenOnManagementPort() throws Exception {
        for (String path : new String[]{"/actuator/env", "/actuator/configprops", "/actuator/heapdump", "/actuator/gateway"}) {
            assertThat(get(managementPort, path).statusCode())
                    .as("관리 포트의 %s", path)
                    .isNotEqualTo(200);
        }
    }

    private HttpResponse<String> get(int port, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
