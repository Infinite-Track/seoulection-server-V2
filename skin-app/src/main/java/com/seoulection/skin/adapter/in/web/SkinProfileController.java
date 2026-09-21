package com.seoulection.skin.adapter.in.web;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.skin.application.service.SkinProfileService;
import com.seoulection.skin.application.dto.result.SkinProfileResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 피부 프로필 조회 — 저장된 최신 리포트를 읽는다(분석하지 않는다).
 *
 * <p>분석({@link SkinAnalysisController})과 컨트롤러를 나눈 이유: 저쪽은 multipart 업로드를 받는 쓰기 입구고,
 * 이쪽은 인자 없는 조회다. 입력 형식도 의존성도 겹치지 않는다.
 *
 * <p>아직 분석하지 않은 사용자는 404가 아니라 <b>200 + {@code {"report": null}}</b>이다 —
 * 가입 직후 분석 전은 오류가 아니라 정상 상태다.
 */
@RestController
@RequestMapping("/api/v1/skin")
@RequiredArgsConstructor
public class SkinProfileController {

    private final SkinProfileService skinProfileService;

    @GetMapping("/me")
    public SkinProfileResult myProfile(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.bare(skinProfileService.findMyProfile(user.userId()));
    }
}
