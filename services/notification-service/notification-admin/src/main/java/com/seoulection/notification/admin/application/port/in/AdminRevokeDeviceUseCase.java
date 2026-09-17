package com.seoulection.notification.admin.application.port.in;

import com.seoulection.notification.admin.application.dto.AdminRevokeDeviceCommand;

/**
 * 운영자의 기기 토큰 강제 해제. 행을 지우지 않고 해제 시각을 남긴다(사용자 해제와 같다).
 *
 * @return 실제로 해제했으면 true. 없음·다른 사용자 소유·이미 해제면 false
 *         (사용자 API 와 달리 운영자에게는 결과를 알려준다 — 신뢰된 호출자다)
 */
public interface AdminRevokeDeviceUseCase {

    boolean revoke(AdminRevokeDeviceCommand command);
}
