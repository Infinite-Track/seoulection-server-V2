package com.seoulection.identity.legal.adapter.in.web;

import com.seoulection.identity.legal.application.port.in.FindNotifiableUsersUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * notification-service 가 <b>발송 직전에</b> 부르는 수신 대상 조회(T099, contracts/notification-feeds.md).
 *
 * <p>응답은 {@code ApiResponse} 로 감싸지 않은 id 배열이다({@code [1, 5, 9]}) — 서비스 간 계약이라 공개 API 와 섞지 않는다.
 *
 * <p>🔴 <b>내부 전용.</b> {@code /internal/**} 는 identity 에서 인증 없이 열려 있고 게이트웨이가 라우팅하지 않는다.
 * 게이트웨이에 이 경로를 넣으면 누구나 동의자 목록을 볼 수 있다.
 */
@RestController
@RequestMapping("/internal/v1/users")
@RequiredArgsConstructor
public class InternalNotifiableUserController {

    private final FindNotifiableUsersUseCase findNotifiableUsers;

    @GetMapping("/notifiable")
    public List<Long> notifiable() {
        return findNotifiableUsers.notifiableUserIds();
    }
}
