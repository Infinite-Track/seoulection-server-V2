package com.seoulection.notification.presentation;

import com.seoulection.notification.domain.entity.DeviceRegistration;
import com.seoulection.notification.domain.repository.DeviceRegistrationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * 기기 등록 관리 — 어드민 전용.
 *
 * <p><b>왜 필요한가:</b> 사용자가 "푸시가 안 온다" 또는 "지운 기기로 계속 온다"고 문의할 때,
 * 지금은 죽은 토큰을 손으로 정리할 방법이 없다. 제공자(FCM)가 실패를 알려주는 경로는
 * 발송 시점에만 동작하고, 발송이 없으면 죽은 토큰이 계속 남는다.
 *
 * <p>🔴 <b>지우지 않고 revoked_at 을 찍는다.</b> 행을 삭제하면 같은 토큰이 다시 등록될 때
 * "처음 본 기기"가 되어, 문제가 반복돼도 이력이 남지 않는다. 또 uk_device_token 이 유일 제약이라
 * 삭제와 재등록 사이의 경합을 다루기도 까다롭다.
 */
@RestController
@RequestMapping("/internal/admin/v1/notifications/devices")
@RequiredArgsConstructor
public class AdminDeviceController {

    private final DeviceRegistrationRepository repository;

    @Value("${app.service-api-key:}")
    private String serviceKey;

    /** 한 사용자의 살아 있는 기기 목록. 어드민이 무엇을 지울지 고르는 데 쓴다. */
    @GetMapping
    public List<DeviceResponse> list(@RequestParam Long userId,
                                     @RequestHeader(value = "X-Service-Key", defaultValue = "") String key) {
        authorize(key);
        return repository.activeOf(userId).stream().map(DeviceResponse::from).toList();
    }

    /**
     * 기기 등록 해제 — 이 토큰으로는 더 이상 발송하지 않는다.
     *
     * <p>이미 해제된 등록에 다시 불러도 성공으로 둔다(멱등). 어드민이 두 번 눌렀을 때
     * 404 를 보여 줄 이유가 없다 — 원하는 상태는 이미 이뤄져 있다.
     */
    @DeleteMapping("/{registrationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable Long registrationId,
                       @RequestHeader(value = "X-Service-Key", defaultValue = "") String key) {
        authorize(key);
        repository.revoke(registrationId);
    }

    private void authorize(String actual) {
        if (serviceKey.isBlank() || !MessageDigest.isEqual(serviceKey.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    /**
     * 토큰 전문을 내보내지 않는다. 어드민 화면은 "어느 기기인가"를 구분하기만 하면 되고,
     * 토큰이 있으면 그것만으로 그 기기에 푸시를 보낼 수 있다.
     */
    public record DeviceResponse(Long id, String platform, String tokenPreview) {

        // 등록 시각은 도메인 레코드에 없다(엔티티에만 있다). 어드민이 기기를 고르는 데는
        // 플랫폼과 토큰 앞뒤로 충분하므로 굳이 도메인을 넓히지 않는다.
        static DeviceResponse from(DeviceRegistration registration) {
            return new DeviceResponse(registration.id(),
                    registration.platform() == null ? null : registration.platform().name(),
                    preview(registration.deviceToken()));
        }

        private static String preview(String token) {
            if (token == null || token.length() <= 12) return "****";
            return token.substring(0, 6) + "…" + token.substring(token.length() - 4);
        }
    }
}
