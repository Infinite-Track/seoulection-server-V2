package com.seoulection.common;

/**
 * 로그인(세션)이 필요한 요청인데 인증 정보가 없을 때 던진다.
 * {@code GlobalExceptionHandler}가 401 {@code UNAUTHENTICATED}로 변환한다.
 *
 * <p>인증은 특정 도메인이 아닌 횡단 관심사라 {@code common}에 둔다(여러 도메인이 의존해도
 * 도메인 간 직접 결합이 생기지 않도록). 보호 엔드포인트가 늘면 이 throw를 인터셉터/Spring
 * Security 경계로 승격하되, 예외 타입 자체는 여기 그대로 둔다.
 */
public class UnauthenticatedException extends RuntimeException {

    public UnauthenticatedException(String message) {
        super(message);
    }
}
