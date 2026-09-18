package com.seoulection.configuration.security;

import com.seoulection.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * actuator가 <b>관리 포트에서만</b> 열리는지 검증한다 — 두 방향을 모두 본다.
 *
 * <p>한 방향만 보면 각각 다르게 틀린다:
 * <ul>
 *   <li>"앱 포트에서 막히나"만 보면 <b>관리 포트에서도 안 열린</b> 상태가 통과한다
 *       → Prometheus가 아무것도 못 긁는데 테스트는 초록불이다.</li>
 *   <li>"관리 포트에서 열리나"만 보면 <b>앱 포트에도 열린</b> 상태가 통과한다
 *       → Caddy를 통해 인터넷에 지표가 나간다.</li>
 * </ul>
 *
 * <p>{@code @SpringBootTest(MOCK)}으로는 이 검증이 성립하지 않는다 — 서블릿 컨테이너가 뜨지 않아
 * 포트라는 개념 자체가 없다. 그래서 여기서만 {@code RANDOM_PORT}로 실제 커넥터 둘을 띄운다.
 * ({@code management.server.port=0}으로 관리 포트도 랜덤 할당해 CI 병렬 실행 시 포트 충돌을 피한다.)
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "management.server.port=0"
)
@Import(TestcontainersConfiguration.class)
class ActuatorPortSeparationTest {

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @LocalServerPort
    int appPort;

    @LocalManagementPort
    int managementPort;

    @Test
    @DisplayName("★ 두 포트는 실제로 다르다 — 같으면 관리 체인의 permitAll이 전 API에 걸린다")
    void ports_areSeparated() {
        assertThat(managementPort).isNotEqualTo(appPort);
    }

    @Test
    @DisplayName("★ 관리 포트에서는 Prometheus 지표가 실제로 나온다 (막기만 하고 안 열린 상태를 잡는다)")
    void prometheus_isServedOnManagementPort() throws Exception {
        HttpResponse<String> response = get(managementPort, "/actuator/prometheus");

        assertThat(response.statusCode()).isEqualTo(200);
        // 레지스트리가 실제로 물려 있는지까지 본다. 200이어도 본문이 비면 스크레이프는 무의미하다.
        assertThat(response.body())
                .contains("jvm_memory_used_bytes")
                .contains("application=\"product-service\"");
    }

    @Test
    @DisplayName("liveness 프로브가 관리 포트에서 열린다 — 컨테이너 healthcheck가 이걸 쓴다")
    void livenessProbe_isServedOnManagementPort() throws Exception {
        HttpResponse<String> response = get(managementPort, "/actuator/health/liveness");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("UP");
    }

    @Test
    @DisplayName("★ 앱 포트에서는 actuator가 200을 주지 않는다 — Caddy가 프록시하는 포트다")
    void actuator_isNotServedOnApplicationPort() throws Exception {
        for (String path : new String[]{
                "/actuator/prometheus", "/actuator/health", "/actuator/health/liveness", "/actuator"}) {
            assertThat(get(appPort, path).statusCode())
                    .as("앱 포트의 %s", path)
                    .isNotEqualTo(200);
        }
    }

    @Test
    @DisplayName("노출하지 않은 엔드포인트는 관리 포트에서도 닫혀 있다 — env/configprops는 시크릿을 싣는다")
    void unexposedEndpoints_stayClosedEvenOnManagementPort() throws Exception {
        // include 목록에 health·prometheus만 넣었다. env는 JWT_SECRET·DB 비밀번호가,
        // heapdump는 힙 전체가 나가는 경로라 관리 포트에서도 열려선 안 된다.
        for (String path : new String[]{"/actuator/env", "/actuator/configprops", "/actuator/heapdump"}) {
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
