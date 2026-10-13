package com.seoulection.common.logging;

/**
 * 요청 로그의 MDC 키. 로그 패턴({@code logging.pattern.correlation})이 이 이름으로 읽는다.
 *
 * <p><b>왜 common 에 있나:</b> 값을 넣는 쪽과 지우는 쪽이 다른 모듈이다 —
 * 요청 ID·정리는 {@code configuration:web} 의 {@code RequestLoggingFilter}, userId 는
 * {@code configuration:security} 의 신원 필터가 넣는다. 두 모듈은 서로 의존하지 않으므로
 * 둘 다 보는 곳에 이름을 둔다. 문자열을 양쪽에 따로 적으면 한쪽만 바뀌어도 컴파일은 된다.
 */
public final class RequestLogKeys {

    public static final String REQUEST_ID = "requestId";
    public static final String USER_ID = "userId";

    private RequestLogKeys() {
    }
}
