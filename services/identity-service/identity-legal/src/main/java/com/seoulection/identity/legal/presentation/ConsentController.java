package com.seoulection.identity.legal.presentation;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.identity.legal.application.ConsentService;
import com.seoulection.identity.legal.domain.ConsentSource;
import com.seoulection.identity.legal.presentation.dto.ConsentAcceptRequest;
import com.seoulection.identity.legal.presentation.dto.ConsentStatusResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 로그인 사용자의 현재 문서 버전별 동의 조회·기록 API. */
@RestController
@RequestMapping("/api/v1/users/me/consents")
@RequiredArgsConstructor
public class ConsentController {

    private final ConsentService consentService;

    @GetMapping
    public ConsentStatusResponse status(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.bare(ConsentStatusResponse.from(consentService.status(user.userId())));
    }

    @PostMapping
    public ConsentStatusResponse accept(@Valid @RequestBody ConsentAcceptRequest request,
                                        @AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.bare(ConsentStatusResponse.from(
                consentService.accept(user.userId(), request.items(), ConsentSource.WEB)));
    }
}
