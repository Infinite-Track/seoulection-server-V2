package com.seoulection.identity.legal.application.port.in;

import java.util.List;

/** 알림 수신에 (현재 문서 버전으로) 동의한 사용자. notification-service 의 내부 API 로만 나간다. */
public interface FindNotifiableUsersUseCase {

    List<Long> notifiableUserIds();
}
