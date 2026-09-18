package com.seoulection.configuration.security;

/**
 * 유효한 인증 정보가 없을 때 던진다 — 토큰이 없거나·형식이 틀리거나·위조·만료·취소(로그아웃)됐을 때.
 *
 * <p><b>실패 사유를 구분하지 않는다.</b> "서명은 맞는데 만료됐다" 같은 정보를 알려주면 공격자에게 단서를 준다.
 * 구분은 로그에만 남기고, 밖으로는 언제나 같은 401 {@code UNAUTHENTICATED}가 나간다.
 *
 * <p>인증은 특정 도메인이 아닌 횡단 관심사라 {@code common}에 둔다(여러 도메인이 의존해도
 * 도메인 간 직접 결합이 생기지 않도록).
 *
 * <p><b>이 예외를 401로 바꾸는 곳이 둘이다</b> — Security 필터체인이 {@code DispatcherServlet}보다
 * 앞이라 필터에서 막힌 요청은 {@code @RestControllerAdvice}에 닿지 못하기 때문이다:
 * <ul>
 *   <li>{@code configuration.security.ApiResponseAuthenticationEntryPoint} — 필터 구역(대부분의 경우)</li>
 *   <li>{@code GlobalExceptionHandler} — 컨트롤러·서비스 구역(예: 갱신 시 리프레시 토큰이 무효)</li>
 * </ul>
 * 둘은 <b>글자 하나까지 같은 본문</b>을 내야 한다. 어긋나면 클라이언트 입장에선
 * "같은 401인데 어떨 땐 파싱되고 어떨 땐 안 되는" API가 된다.
 */
public class UnauthenticatedException extends RuntimeException {

    public UnauthenticatedException(String message) {
        super(message);
    }
}
