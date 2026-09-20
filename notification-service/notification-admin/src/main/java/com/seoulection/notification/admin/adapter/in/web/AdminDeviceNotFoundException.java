package com.seoulection.notification.admin.adapter.in.web;

/** 해제할 활성 등록이 없다(없음·다른 사용자 소유·이미 해제). 운영자에게는 구분 없이 404 로 알린다. */
public class AdminDeviceNotFoundException extends RuntimeException {
    public AdminDeviceNotFoundException(Long userId) {
        super("해제할 기기 등록이 없다: userId=" + userId);
    }
}
