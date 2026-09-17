package com.seoulection.identity.legal.application.port.in;

import com.seoulection.identity.legal.application.dto.ConsentStatus;

/** 내 동의 상태. skin-service 가 이 응답으로 피부 분석 가능 여부를 fail-closed 로 판정한다. */
public interface GetConsentStatusUseCase {

    ConsentStatus status(Long userId);
}
