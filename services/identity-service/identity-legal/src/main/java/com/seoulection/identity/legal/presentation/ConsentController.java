package com.seoulection.identity.legal.presentation;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.identity.legal.application.ConsentService;
import com.seoulection.identity.legal.domain.ConsentSource;
import com.seoulection.identity.legal.domain.ConsentType;
import com.seoulection.identity.legal.presentation.dto.ConsentAcceptRequest;
import com.seoulection.identity.legal.presentation.dto.ConsentStatusResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 로그인 사용자의 현재 문서 버전별 동의 조회·기록·철회 API. */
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

    /**
     * 선택 동의 철회 — 본문 없이 204. 이미 철회했거나 동의한 적이 없어도 204(멱등).
     *
     * <p>목록 밖 {@code type} 은 경로 변수 변환 실패로 400 {@code INVALID_INPUT}
     * (공통 핸들러의 {@code MethodArgumentTypeMismatchException}), 필수 항목은 400 {@code CONSENT_NOT_WITHDRAWABLE}.
     */
    @DeleteMapping("/{type}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdraw(@PathVariable ConsentType type,
                         @AuthenticationPrincipal AuthenticatedUser user) {
        consentService.withdraw(user.userId(), type);
    }
}
