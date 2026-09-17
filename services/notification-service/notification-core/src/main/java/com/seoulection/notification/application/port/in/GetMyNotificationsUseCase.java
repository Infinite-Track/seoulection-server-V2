package com.seoulection.notification.application.port.in;

import com.seoulection.notification.domain.model.Notification;

import java.util.List;

/** 요청 주체의 알림 목록. 남의 알림을 지목할 방법이 없도록 userId 로만 시작한다. */
public interface GetMyNotificationsUseCase {

    List<Notification> myNotifications(Long userId, int limit);
}
