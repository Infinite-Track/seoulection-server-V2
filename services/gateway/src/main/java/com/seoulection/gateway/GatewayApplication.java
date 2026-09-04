package com.seoulection.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 외부 트래픽의 유일한 진입점.
 *
 * <p>하는 일은 셋뿐이다: 경로에 따라 하류 서비스로 넘기고, 토큰의 <b>서명·만료</b>를 확인하고,
 * 자기가 만드는 오류 응답을 다른 서비스와 같은 형식으로 쓴다.
 *
 * <p>🔴 <b>여기는 보안 경계가 아니다.</b> 실제 경계는 각 서비스의 {@code SecurityConfig} 다
 * (contracts/gateway-routes.md 불변조건 2). 게이트웨이의 공개 목록이 틀려도 서비스가 막는다.
 * 반대로 게이트웨이만 맞고 서비스가 틀리면 뚫린다 — <b>두 곳이 어긋나면 서비스 쪽이 옳다.</b>
 */
@SpringBootApplication
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
