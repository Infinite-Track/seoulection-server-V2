package com.seoulection.configuration.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

import java.util.List;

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

    /**
     * 알아낸 신원을 <b>요청 속성</b>에도 남긴다 — 같은 요청의 ASYNC·ERROR 디스패치가 이걸 다시 읽는다.
     *
     * <p>🔴 이게 없으면 SSE({@code SseEmitter})·{@code DeferredResult} 가 끝날 때 응답이 닫히지 않는다(2026-10-21 EKS,
     * 회원 분석 SSE). 그 완료는 ASYNC 디스패치로 Security 체인을 한 번 더 지나는데, 이 필터는
     * {@code OncePerRequestFilter} 기본값대로 그 디스패치를 건너뛰고, {@code SecurityContextHolderFilter} 는 이 저장소에서
     * 컨텍스트를 읽는다 — 비어 있으니 {@code anyRequest().authenticated()} 가 익명으로 거부하고, 이미 나간 응답에
     * 401 을 쓰지 못해 응답이 끊긴다. STATELESS 체인이 쓰는 저장소가 바로 이 요청 속성 저장소다.
     *
     * <p>대안을 고르지 않은 이유(모든 서비스·게이트웨이가 이 클래스를 쓴다):
     * <ul>
     *   <li>ASYNC·ERROR 디스패치에서도 이 필터를 다시 돌리기 — token 모드는 15분짜리 SSE 끝에서 토큰을 <b>다시 검증</b>한다.
     *       그사이 만료·로그아웃되면 같은 증상이 다시 나고, 디스패치마다 Redis 를 한 번 더 부른다.</li>
     *   <li>{@code dispatcherTypeMatchers(ASYNC, ERROR).permitAll()} — 서비스마다 {@code SecurityConfig} 를 고쳐야 하고
     *       하나라도 빠뜨리면 그 서비스만 조용히 깨진다. "보호가 기본값"인 체인에 디스패치 단위 예외를 여는 셈이기도 하다.</li>
     * </ul>
     * 이 방식은 REQUEST 디스패치에서 한 번 판정한 신원을 그대로 이어 쓴다 — Spring Security 의 자체 인증 필터들이 하는 일과 같다.
     */
    private final SecurityContextRepository securityContextRepository = new RequestAttributeSecurityContextRepository();

    /** 요청 주체를 {@code SecurityContext} 에 채우고, 같은 요청의 이후 디스패치를 위해 요청 속성에도 남긴다. */
    protected final void authenticate(AuthenticatedUser user, HttpServletRequest request, HttpServletResponse response) {
        // 공유 컨텍스트를 고치지 않고 새로 만든다 — Spring Security 가 권하는 방식(다른 스레드와 섞이지 않는다).
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }
}
