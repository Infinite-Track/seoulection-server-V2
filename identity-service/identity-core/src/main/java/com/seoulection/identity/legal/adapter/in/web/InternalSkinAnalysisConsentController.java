package com.seoulection.identity.legal.adapter.in.web;

import com.seoulection.identity.legal.adapter.in.web.dto.SkinAnalysisConsentResponse;
import com.seoulection.identity.legal.application.port.in.CheckSkinAnalysisConsentUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * skin-service 가 <b>분석 직전에</b> 부르는 동의 확인(contracts/internal-consent.md).
 *
 * <p>사용자 토큰이 아니라 서비스 키로 부른다 — skin 이 사용자 토큰을 들고 다니지 않게 하려고
 * 공개 API({@code GET /api/v1/users/me/consents}) 대신 만들었다(2026-09-17). 대상 userId 는 skin 이
 * 게이트웨이의 신원 헤더에서 얻은 값이다.
 *
 * <p>🔴 <b>내부 전용.</b> {@code /internal/**} 는 {@code ServiceKeyFilter} 가 {@code X-Service-Key} 로 잠그고
 * 게이트웨이는 라우팅하지 않는다. 키를 가진 호출자는 <b>아무 사용자의 동의 여부(참/거짓)</b>를 볼 수 있다.
 *
 * <p>응답은 {@code ApiResponse} 봉투 없이 그대로다 — notifiable 내부 API 와 같은 규칙.
 */
@RestController
@RequestMapping("/internal/v1/users")
@RequiredArgsConstructor
public class InternalSkinAnalysisConsentController {

    private final CheckSkinAnalysisConsentUseCase checkSkinAnalysisConsent;

    @GetMapping("/{userId}/consents/skin-analysis")
    public SkinAnalysisConsentResponse skinAnalysis(@PathVariable Long userId) {
        return new SkinAnalysisConsentResponse(checkSkinAnalysisConsent.allRequiredForSkinAnalysis(userId));
    }
}
