package com.seoulection.skin.adapter.in.web;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.skin.application.port.out.ConsentGate;
import com.seoulection.skin.application.service.SkinAnalysisService;
import com.seoulection.skin.application.dto.result.SkinAnalysisReportResult;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * 셀카 기반 피부 분석 API.
 *
 * <p><b>입구(entry point) 분리:</b> 현재는 백엔드가 이미지를 직접 수신(MultipartFile)하지만,
 * 분석 서비스에는 {@code byte[]}만 넘긴다. 추후 "프론트가 업로드한 URL 수신" 방식으로 바뀌어도
 * 이 컨트롤러의 입력부만 교체하면 되고, 서비스/도메인은 그대로다.
 */
@RestController
@RequestMapping("/api/v1/skin")
@RequiredArgsConstructor
public class SkinAnalysisController {

    private final SkinAnalysisService skinAnalysisService;
    private final ConsentGate consentGate;

    /**
     * 인증은 이미 Security 필터에서 끝났다 — 여기 도달했다는 것 자체가 유효한 토큰을 가졌다는 뜻이다.
     * 따라서 입력 검증보다 인증이 먼저라는 순서(FR-009)도 필터체인이 구조적으로 보장한다.
     */
    /**
     * @param sharpness 프론트가 촬영 시점에 계산한 사진 선명도(0.0~1.0). <b>선택값</b> — 안 보내면
     *                  {@code null}로 넘어가고, 추천 계산은 어드민이 설정한 기본값으로 대신한다.
     */
    @PostMapping(value = "/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SkinAnalysisReportResult analyze(@RequestParam("image") MultipartFile image,
                                            @RequestParam(value = "sharpness", required = false) Double sharpness,
                                            @AuthenticationPrincipal AuthenticatedUser user) {
        // 사진·피부 상태를 외부 분석기에 보내기 전에 서버가 현재 버전의 동의를 확인한다.
        // 화면 체크만 믿으면 API 직접 호출로 우회할 수 있다.
        consentGate.requireSkinAnalysisConsents(user.userId());
        validateImage(image);

        byte[] imageData = readBytes(image);
        return ApiResponse.bare(skinAnalysisService.analyze(imageData, user.userId(), sharpness));
    }

    private void validateImage(MultipartFile image) {
        if (image == null || image.isEmpty()) {
            throw new IllegalArgumentException("Please attach a selfie image.");
        }
        String contentType = image.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new IllegalArgumentException("Only image files can be uploaded.");
        }
    }

    private byte[] readBytes(MultipartFile image) {
        try {
            return image.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Something went wrong while reading the image.", e);
        }
    }
}
