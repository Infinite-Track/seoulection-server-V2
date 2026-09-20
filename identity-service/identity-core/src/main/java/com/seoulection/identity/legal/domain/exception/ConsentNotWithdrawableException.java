package com.seoulection.identity.legal.domain.exception;

import com.seoulection.identity.legal.domain.model.ConsentType;
import com.seoulection.common.exception.DomainException;
import com.seoulection.common.exception.ErrorStatus;

/**
 * 개별 철회를 받지 않는 필수 동의를 철회하려 했다.
 *
 * <p>{@link DomainException} 이므로 공통 핸들러({@code CommonWebExceptionHandler.handleDomain})가 400 으로 내린다 —
 * 전용 핸들러를 따로 두지 않는다(두면 같은 예외에 핸들러가 둘이 된다).
 */
public class ConsentNotWithdrawableException extends DomainException {

    public ConsentNotWithdrawableException(ConsentType type) {
        super("Consent type is not withdrawable: " + type);
    }

    @Override
    public String code() {
        return "CONSENT_NOT_WITHDRAWABLE";
    }

    @Override
    public String userMessage() {
        return "This item is required to use the service and can't be withdrawn on its own.";
    }

    @Override
    public ErrorStatus errorStatus() {
        return ErrorStatus.BAD_REQUEST;
    }
}
