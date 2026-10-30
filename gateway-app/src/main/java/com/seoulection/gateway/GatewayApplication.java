package com.seoulection.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 외부 트래픽의 유일한 진입점.
 *
 * <p>하는 일: 경로에 따라 하류 서비스로 넘기고, 토큰을 <b>전체 검증</b>(서명·만료·취소·세대)하고,
 * 검증된 신원을 헤더로 붙이고(클라이언트가 보낸 신원 헤더는 먼저 제거), 자기가 만드는 오류 응답을
 * 다른 서비스와 같은 형식으로 쓴다(research.md R3).
 *
 * <p>🔴 <b>header 모드 서비스(skin·product·notification)에게는 여기가 인증 경계다.</b> 그 서비스들은
 * 토큰을 보지 않고 게이트웨이가 붙인 헤더를 믿는다. 인가(무엇이 공개인가)의 경계는 여전히 각 서비스의
 * {@code SecurityConfig} 다 — 두 목록이 어긋나면 서비스 쪽이 옳다.
 *
 * <p>⚠️ 스캔 범위에 {@code configuration.security} 만 더한다. {@code scanBasePackages} 는 기본값에 더하지 않고
 * <b>대체</b>하므로 자기 패키지도 같이 적는다(#38). {@code com.seoulection.common} 전체로 넓히면
 * {@code common.exception} 의 {@code CommonExceptionHandler} 까지 들어온다 — 게이트웨이는 그걸 쓰지 않는다(#36).
 */
@SpringBootApplication(scanBasePackages = {"com.seoulection.gateway", "com.seoulection.configuration.security"})
@ConfigurationPropertiesScan("com.seoulection.gateway.config")
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
