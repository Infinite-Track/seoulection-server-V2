package com.seoulection.identity.legal.application.port.in;

import com.seoulection.identity.legal.domain.model.ConsentType;

/** 동의 철회. 철회할 수 없는 항목이면 예외({@code ConsentNotWithdrawableException}). */
public interface WithdrawConsentUseCase {

    void withdraw(Long userId, ConsentType type);
}
