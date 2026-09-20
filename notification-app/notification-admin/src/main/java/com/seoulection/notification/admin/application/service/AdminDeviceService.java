package com.seoulection.notification.admin.application.service;

import com.seoulection.notification.admin.application.dto.AdminRegisterDeviceCommand;
import com.seoulection.notification.admin.application.dto.AdminRevokeDeviceCommand;
import com.seoulection.notification.admin.application.port.in.AdminRegisterDeviceUseCase;
import com.seoulection.notification.admin.application.port.in.AdminRevokeDeviceUseCase;
import com.seoulection.notification.application.port.out.DeviceRegistrationRepository;
import com.seoulection.notification.domain.model.DeviceRegistration;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 운영자의 기기 토큰 관리. 저장소는 core 의 out 포트를 그대로 쓴다 — DB 를 나누지 않는 CQRS 다.
 *
 * <p>감사는 <b>구조화 로그</b>로만 남긴다(2026-09-17 결정). 조회가 필요해지면 테이블로 옮긴다.
 * ⚠️ 기기 토큰 원문은 로그에 남기지 않는다 — 로그가 새면 그 기기로 푸시를 보낼 수 있는 값이다. 끝 6자만 남긴다.
 */
@Service
@RequiredArgsConstructor
public class AdminDeviceService implements AdminRegisterDeviceUseCase, AdminRevokeDeviceUseCase {

    private static final Logger audit = LoggerFactory.getLogger("ADMIN_AUDIT");

    private final DeviceRegistrationRepository devices;

    @Override
    public DeviceRegistration register(AdminRegisterDeviceCommand command) {
        DeviceRegistration registered = devices.register(command.userId(), new DeviceRegistration(
                null, command.userId(), command.deviceToken(), command.platform(), null));
        audit.info("action=DEVICE_REGISTER operator={} userId={} registrationId={} platform={} token=…{}",
                command.operator(), command.userId(), registered.id(), command.platform(), tail(command.deviceToken()));
        return registered;
    }

    @Override
    public boolean revoke(AdminRevokeDeviceCommand command) {
        boolean revoked = devices.revokeOwned(command.userId(), command.deviceToken());
        audit.info("action=DEVICE_REVOKE operator={} userId={} revoked={} token=…{}",
                command.operator(), command.userId(), revoked, tail(command.deviceToken()));
        return revoked;
    }

    private static String tail(String token) {
        return token.length() <= 6 ? "" : token.substring(token.length() - 6);
    }
}
