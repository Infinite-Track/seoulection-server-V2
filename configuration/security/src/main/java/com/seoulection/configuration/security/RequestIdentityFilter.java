package com.seoulection.configuration.security;

import org.springframework.web.filter.OncePerRequestFilter;

/**
 * "이 요청을 보낸 주체가 누구인지 알아내는" 필터의 공통 타입.
 *
 * <p>구현이 둘이고 <b>서비스마다 하나만 활성</b>된다:
 * <ul>
 *   <li>{@link JwtAuthenticationFilter} — 토큰을 직접 검증한다. <b>게이트웨이·identity</b> 가 쓴다.</li>
 *   <li>{@link HeaderAuthenticationFilter} — 게이트웨이가 붙인 헤더를 읽는다. <b>나머지 서비스</b> 가 쓴다.</li>
 * </ul>
 *
 * <p><b>왜 공통 타입이 필요한가:</b> 각 서비스의 {@code SecurityConfig} 가 이 타입 하나만 주입받으면
 * 모드가 바뀌어도 설정 코드가 안 바뀐다. 구체 타입을 주입받으면 모드를 바꿀 때마다 설정을 고쳐야 하고,
 * 고치는 걸 빠뜨리면 <b>기동조차 안 된다</b>(빈이 없어서).
 *
 * <p><b>둘 다 요청을 거부하지 않는다.</b> 신원을 알아내지 못하면 {@code SecurityContext} 를 비워둔 채
 * 통과시키고, 들여보낼지는 {@code authorizeHttpRequests} 가 정한다. 공개 엔드포인트는 신원이 없는 게 정상이라
 * 필터가 직접 거부하면 그것까지 막힌다.
 */
public abstract class RequestIdentityFilter extends OncePerRequestFilter {
}
