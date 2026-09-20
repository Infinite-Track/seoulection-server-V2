package com.seoulection.notification.adapter.in.web;

/** 없거나 <b>남의</b> 알림. 둘을 구분해 알려주지 않는다 — 존재 여부가 정보가 된다. */
public class NotificationNotFoundException extends RuntimeException {
    public NotificationNotFoundException(Long id) {
        super("알림을 찾을 수 없다: " + id);
    }
}
