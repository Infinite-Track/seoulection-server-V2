package com.seoulection.notification.adapter.in.web;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.notification.application.port.in.GetMyNotificationsUseCase;
import com.seoulection.notification.application.port.in.MarkNotificationReadUseCase;
import com.seoulection.notification.domain.model.Notification;
import com.seoulection.notification.adapter.in.web.dto.NotificationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 알림 조회·읽음.
 *
 * <p>⚠️ 목록은 언제나 <b>요청 주체의 것만</b> 돌려준다 — 조회가 토큰(헤더)의 userId 로만 시작하므로
 * 남의 알림을 지목할 방법이 없다.
 */
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private static final int DEFAULT_LIMIT = 30;

    private final GetMyNotificationsUseCase getMyNotifications;
    private final MarkNotificationReadUseCase markNotificationRead;

    @GetMapping
    public ApiResponse<List<NotificationResponse>> myNotifications(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(defaultValue = "" + DEFAULT_LIMIT) int limit) {
        List<Notification> found = getMyNotifications.myNotifications(user.userId(), Math.min(limit, 100));
        return ApiResponse.ok(found.stream().map(NotificationResponse::from).toList());
    }

    /** 없거나 남의 알림이면 404 — "있는데 못 읽는다"와 구분할 필요가 없다(존재 여부를 알려줄 이유도 없다). */
    @PatchMapping("/{notificationId}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@AuthenticationPrincipal AuthenticatedUser user,
                         @PathVariable Long notificationId) {
        if (!markNotificationRead.markRead(user.userId(), notificationId)) {
            throw new NotificationNotFoundException(notificationId);
        }
    }
}
