package com.seoulection.notification.admin.application.port.in;

import com.seoulection.notification.admin.application.dto.AdminRegisterDeviceCommand;
import com.seoulection.notification.domain.model.DeviceRegistration;

/**
 * 운영자의 기기 토큰 강제 생성.
 *
 * <p>🔴 <b>그 사용자의 알림이 이 기기로 발송된다.</b> 알림 내용이 다른 기기로 새는 경로이므로 누가 했는지 반드시 남긴다.
 * <p>⚠️ 이미 다른 사용자에게 붙은 토큰이면 <b>소유자가 이 사용자로 옮겨진다</b>(저장소의 되살리기 규칙, 사용자 등록과 같다).
 * <p>⚠️ userId 의 존재는 확인하지 않는다 — 없는 사용자면 수신 대상에 잡히지 않아 발송되지 않는다.
 */
public interface AdminRegisterDeviceUseCase {

    DeviceRegistration register(AdminRegisterDeviceCommand command);
}
