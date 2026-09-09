package com.seoulection.common.exception;

/**
 * 사용자에게 사유를 알려줄 수 있는 도메인 실패의 공통 부모.
 *
 * <p>이 타입이 있는 이유는 순환을 끊기 위해서다. 예전에는 전역 예외 핸들러가 도메인 예외 타입을
 * 하나씩 import해서, common이 모든 도메인을 참조했다 — 모든 도메인이 common을 참조하는 상황에서
 * 그건 순환이고, 모듈로 쪼갤 수 없는 상태였다. 방향을 뒤집는다: common이 계약을 선언하고 도메인이
 * 구현한다. 핸들러는 이 타입 하나만 알면 되고, 도메인 예외가 늘어도 핸들러는 그대로다.
 *
 * <p><b>인터페이스가 아니라 추상 클래스인 이유:</b> Spring의 {@code @ExceptionHandler}는
 * {@code Class<? extends Throwable>}만 받는다. 인터페이스로 두면 그 한 줄에서 컴파일이 안 된다.
 * 도메인 예외들은 어차피 RuntimeException만 상속하고 있어 단일 상속 제약으로 잃는 것이 없다.
 *
 * <p>상태코드가 아니라 {@link ErrorStatus}를 돌려주는 이유는 그 타입의 주석 참조.
 */
public abstract class DomainException extends RuntimeException {

    protected DomainException(String internalDetail) {
        super(internalDetail);
    }

    protected DomainException(String internalDetail, Throwable cause) {
        super(internalDetail, cause);
    }

    /** 클라이언트가 분기에 쓰는 안정적인 식별자. 바꾸면 클라이언트가 깨진다. */
    public abstract String code();

    /** 사용자에게 그대로 보여줄 문구. 내부 사정을 담지 않는다. */
    public abstract String userMessage();

    public abstract ErrorStatus errorStatus();
}
