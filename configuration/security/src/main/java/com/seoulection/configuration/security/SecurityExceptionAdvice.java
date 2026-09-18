package com.seoulection.configuration.security;

import com.seoulection.common.response.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.http.HttpStatus;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 인증과 토큰 저장소에 관한 예외 처리 — 이 둘을 쓰는 모든 서비스가 공유한다.
 *
 * <p><b>왜 platform/web 이 아닌가:</b> {@link UnauthenticatedException} 이 이 모듈에 살고,
 * platform/web 은 platform/security 에 의존하지 않는다(방향이 반대다).
 *
 * <p>🔴 저장소 장애는 <b>401 이 아니라 503</b> 이다. 401 을 주면 클라이언트가 로그인 만료로 오해해
 * 갱신을 시도하고, 그것도 실패해 사용자를 튕겨낸다.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecurityExceptionAdvice {

    private static final Logger log = LoggerFactory.getLogger(SecurityExceptionAdvice.class);

    /** 로그인(세션) 필요한데 인증 정보 없음 → 401 */
    @ExceptionHandler(UnauthenticatedException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnauthenticated(UnauthenticatedException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.fail("UNAUTHENTICATED", e.getMessage()));
    }

    /**
     * 토큰 저장소(Redis) 접근 실패 → 503. <b>401이 아니다.</b>
     *
     * <p>401을 주면 클라이언트가 "로그인이 만료됐다"고 오해해 갱신을 시도하고, 그것도 실패해
     * 결국 사용자를 로그아웃시켜 버린다. Redis가 잠깐 죽은 것뿐인데 전 사용자가 튕겨나가는 건 과잉 피해다.
     * 503은 "서버 문제이니 잠시 후 재시도하라"는 정직한 신호다.
     *
     * <p>이건 컨트롤러 구역(로그인·갱신)용이다. 보호 엔드포인트는 저장소 조회가 <b>필터 안</b>에서
     * 일어나 여기 닿지 못하므로, {@code JwtAuthenticationFilter}가 같은 응답을 직접 쓴다.
     */
    @ExceptionHandler({RedisConnectionFailureException.class, RedisSystemException.class, QueryTimeoutException.class})
    public ResponseEntity<ApiResponse<Void>> handleStoreUnavailable(RuntimeException e) {
        log.error("토큰 저장소 접근 실패", e); // 내부 상세(주소·스택)는 로그로만
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.fail("SERVICE_UNAVAILABLE", "Something went wrong. Please try again shortly."));
    }
}
