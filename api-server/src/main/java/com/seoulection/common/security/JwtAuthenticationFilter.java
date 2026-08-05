package com.seoulection.common.security;

import com.seoulection.common.UnauthenticatedException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * {@code Authorization: Bearer <token>} 헤더를 읽어 {@code SecurityContext}에 인증 주체를 채운다.
 *
 * <p><b>이 필터는 요청을 거부하지 않는다.</b> 헤더가 없거나·형식이 틀리거나·검증에 실패하면
 * {@code SecurityContext}를 <b>비워둔 채 통과</b>시킨다. 거부는 {@code SecurityConfig}의
 * {@code authorizeHttpRequests}가 판단하고, 401 응답은 {@link ApiResponseAuthenticationEntryPoint}가 쓴다.
 *
 * <p>이렇게 나눈 이유: 공개 엔드포인트(로그인·회원가입)는 토큰이 없는 게 정상이다.
 * 필터가 직접 거부하면 공개 엔드포인트까지 막히므로, "누구인지 알아내는 일"과
 * "들여보낼지 정하는 일"을 분리한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    /**
     * "토큰 저장소에 닿지 못해 검증을 마치지 못했다"는 표시.
     * {@link ApiResponseAuthenticationEntryPoint}가 이걸 보고 401 대신 503을 낸다.
     */
    static final String STORE_UNAVAILABLE_ATTRIBUTE =
            JwtAuthenticationFilter.class.getName() + ".STORE_UNAVAILABLE";

    private final TokenVerifier tokenVerifier;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = extractBearerToken(request);
        if (token != null) {
            try {
                AuthenticatedUser user = tokenVerifier.verify(token);
                // ⚠️ authority를 반드시 채운다. 예전엔 List.of()(빈 목록)였는데, 그 상태로
                // SecurityConfig에 hasRole()을 쓰면 <b>모든 요청이 403</b>이 된다. 반대로 authority를
                // 안 채운 채 authenticated()만 쓰면 게스트 토큰 하나로 보호 엔드포인트가 전부 뚫린다.
                // "누구인가"(주체)와 "무엇을 할 수 있나"(권한)는 여기서 함께 실려야 한다.
                var authentication = new UsernamePasswordAuthenticationToken(
                        user, null, List.of(new SimpleGrantedAuthority(user.role().authority())));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (UnauthenticatedException e) {
                // 위조·만료·취소 — 인증 없이 통과시킨다. 보호 엔드포인트면 EntryPoint가 401을 낸다.
                SecurityContextHolder.clearContext();
            } catch (DataAccessException e) {
                // 토큰 저장소(Redis)에 닿지 못했다 → 취소 여부를 확인할 수 없다.
                //
                // ⚠️ 여기서 곧바로 503을 쓰고 체인을 끊으면 안 된다. 이 필터는 <b>경로를 보지 않으므로</b>
                // 공개 엔드포인트(상품 조회 등)까지 막아버린다 — 프론트가 모든 요청에 토큰을 붙이는 건
                // 표준 관행이라 실제로 재현된다. 인증이 필요한 요청인지 아닌지는 authorizeHttpRequests가 안다.
                //
                // 그래서 '확인 실패'라는 사실만 요청에 표시해 두고 체인을 잇는다:
                //   - 공개 엔드포인트 → 인증이 필요 없으니 그대로 통과(200).
                //   - 보호 엔드포인트 → EntryPoint가 발동하고, 이 표시를 보고 401 대신 503을 낸다.
                // 결과적으로 보호 기능만 fail-closed가 된다(FR-020).
                log.error("토큰 저장소 접근 실패 — 보호 엔드포인트는 거부된다(fail-closed)", e);
                SecurityContextHolder.clearContext();
                request.setAttribute(STORE_UNAVAILABLE_ATTRIBUTE, Boolean.TRUE);
            }
        }
        filterChain.doFilter(request, response);
    }

    /** 헤더가 없거나 {@code Bearer } 접두사가 아니거나 값이 비면 {@code null}(= 인증 정보 없음). */
    private String extractBearerToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            return null;
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? null : token;
    }
}
