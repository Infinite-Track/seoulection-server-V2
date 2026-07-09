package com.seoulection.skin.presentation;

import com.seoulection.common.ApiResponse;
import com.seoulection.common.UnauthenticatedException;
import com.seoulection.skin.application.SkinAnalysisService;
import com.seoulection.skin.application.dto.result.SkinAnalysisReportResult;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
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

    @PostMapping(value = "/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SkinAnalysisReportResult analyze(@RequestParam("image") MultipartFile image, HttpSession session) {
        Long userId = currentUserId(session); // 입력 처리 전에 인증부터 — 미로그인은 401
        validateImage(image);

        byte[] imageData = readBytes(image);
        return ApiResponse.bare(skinAnalysisService.analyze(imageData, userId));
    }

    /** 로그인 시 세션에 담긴 사용자 PK. 없으면 401(분석은 로그인 필수). */
    private Long currentUserId(HttpSession session) {
        Object userId = session.getAttribute("userId");
        if (userId == null) {
            throw new UnauthenticatedException("로그인이 필요합니다.");
        }
        return (Long) userId;
    }

    private void validateImage(MultipartFile image) {
        if (image == null || image.isEmpty()) {
            throw new IllegalArgumentException("셀카 이미지를 첨부해 주세요.");
        }
        String contentType = image.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new IllegalArgumentException("이미지 파일만 업로드할 수 있습니다.");
        }
    }

    private byte[] readBytes(MultipartFile image) {
        try {
            return image.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("이미지를 읽는 중 오류가 발생했습니다.", e);
        }
    }
}
