package com.seoulection.product.presentation;

import com.seoulection.product.application.service.HomeService;
import com.seoulection.product.presentation.dto.response.HomeResponse;
import lombok.RequiredArgsConstructor;
import com.seoulection.configuration.security.AuthenticatedUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/home")
@RequiredArgsConstructor
public class HomeController {

    private final HomeService homeService;

    /**
     * 공개 엔드포인트 — 신원이 있으면 그 유저가 처음 추천받은 상품에 recommended 표시를 붙인다.
     * header 모드에서는 게이트웨이가 공개 경로에서도 유효한 토큰의 신원 헤더를 붙여 준다(GatewayIdentityHeaderFilter).
     */
    @GetMapping
    public HomeResponse getHome(@AuthenticationPrincipal AuthenticatedUser user) {
        return HomeResponse.from(homeService.getHome(user == null ? null : user.userId()));
    }
}
