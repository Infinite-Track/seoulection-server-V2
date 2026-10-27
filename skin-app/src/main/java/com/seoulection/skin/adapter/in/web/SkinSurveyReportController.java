package com.seoulection.skin.adapter.in.web;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.skin.application.dto.result.SkinAnalysisReportResult;
import com.seoulection.skin.application.port.out.ConsentGate;
import com.seoulection.skin.application.service.SkinSurveyReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원의 설문만 리포트 생성. 본문 없이 부른다 — 저장된 최신 설문으로 만든다(먼저 {@code POST /api/v1/survey}).
 * 응답은 사진 분석 결과와 같은 형태이고 {@code source}가 {@code "SURVEY"}다.
 */
@RestController
@RequestMapping("/api/v1/skin")
@RequiredArgsConstructor
public class SkinSurveyReportController {

    private final ConsentGate consentGate;
    private final SkinSurveyReportService skinSurveyReportService;

    @PostMapping("/survey-report")
    public SkinAnalysisReportResult create(@AuthenticationPrincipal AuthenticatedUser user) {
        // 사진 분석과 같은 필수 동의(민감정보·AI 분석 고지 등)다 — 사진에만 해당하는 항목은 없다.
        consentGate.requireSkinAnalysisConsents(user.userId());
        return ApiResponse.bare(skinSurveyReportService.create(user.userId()));
    }
}
