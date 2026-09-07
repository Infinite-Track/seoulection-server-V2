package com.seoulection.common.exception;

/**
 * 도메인이 "이 실패는 어떤 종류인가"를 말하는 어휘.
 *
 * <p>{@code HttpStatus}를 쓰지 않는 이유: 그러면 도메인 예외가 Spring HTTP 타입을 알게 된다.
 * 도메인은 "찾을 수 없다"까지만 말하고, 그게 404라는 결정은 웹 계층이
 * 내린다. 나중에 gRPC나 메시징으로 같은 예외를 실어 보낼 때도 이 어휘는 그대로 쓸 수 있다.
 */
public enum ErrorStatus {

    /** 요청 값이 틀렸다. 클라이언트가 고쳐서 다시 보낼 수 있다. */
    BAD_REQUEST,
    /** 누구인지 모른다. 로그인이 필요하다. */
    UNAUTHORIZED,
    /** 누구인지는 알지만 권한이 없다. */
    FORBIDDEN,
    /** 대상이 없다. */
    NOT_FOUND,
    /** 현재 상태와 충돌한다(중복 등). */
    CONFLICT,
    /** 우리 쪽 의존 대상이 지금 응답하지 못한다. 재시도로 풀릴 수 있다. */
    UNAVAILABLE,
    /** 우리 쪽 버그이거나 데이터가 어긋났다. 클라이언트가 할 수 있는 게 없다. */
    INTERNAL,
}
