package com.seoulection.identity.legal.application.port.in;

import com.seoulection.identity.legal.application.dto.ConsentStatus;
import com.seoulection.identity.legal.domain.model.ConsentSource;
import com.seoulection.identity.legal.domain.model.ConsentType;

import java.util.Set;

/** 동의 기록. 현재 문서 버전으로 남기고, 갱신된 전체 상태를 돌려준다. */
public interface AcceptConsentUseCase {

    ConsentStatus accept(Long userId, Set<ConsentType> types, ConsentSource source);
}
