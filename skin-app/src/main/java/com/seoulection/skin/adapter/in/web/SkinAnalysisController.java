package com.seoulection.skin.adapter.in.web;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.skin.application.port.out.ConsentGate;
import com.seoulection.skin.application.service.GuestSkinAnalysisService;
import com.seoulection.skin.application.service.SkinAnalysisRequestService;
import com.seoulection.skin.application.service.SkinAnalysisService;
import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.GuestSkinAnalysisResult;
import com.seoulection.skin.application.dto.result.SkinAnalysisRequestResult;
import com.seoulection.skin.application.dto.result.SkinAnalysisReportResult;
import com.seoulection.skin.application.dto.result.SkinImageUploadResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
 * 분석 서비스에는 바이트 묶음({@link SkinImageSet})만 넘긴다. 추후 "프론트가 업로드한 URL 수신" 방식으로 바뀌어도
 * 이 컨트롤러의 입력부만 교체하면 되고, 서비스/도메인은 그대로다.
 *
 * <p><b>사진 수:</b> 자체 모델로 가는 두 경로(회원 {@code /analysis-requests}, 비회원 {@code /guest-analyze})는
 * 정면({@code image}) + 좌·우 측면({@code left_image}/{@code right_image}) <b>3장 필수</b>다 — 모델이 세 방향을 모두 요구한다.
 * 동기 {@code /analyze}(AILabTools)만 정면 1장도 받는다(구버전 앱 경로). 측면이 한쪽만 오면 400이다({@link SkinImageSet}).
 */
@RestController
@RequestMapping("/api/v1/skin")
@RequiredArgsConstructor
public class SkinAnalysisController {

    private final SkinAnalysisService skinAnalysisService;
    private final SkinAnalysisRequestService skinAnalysisRequestService;
    private final GuestSkinAnalysisService guestSkinAnalysisService;
    private final ConsentGate consentGate;

    /** 비회원 사진 분석 동의 안내의 현재 버전(민감정보 동의서 제2절). 프론트가 보여준 버전과 다르면 분석하지 않는다. */
    @Value("${legal.guest-skin-analysis-consent-version}")
    private String guestConsentVersion;

    public record GuestAnalysisClaimRequest(@NotBlank String claimToken) {
    }

    public record UploadedAnalysisRequest(@NotBlank String uploadId, Double sharpness) {
    }

    /**
     * 인증은 이미 Security 필터에서 끝났다 — 여기 도달했다는 것 자체가 유효한 토큰을 가졌다는 뜻이다.
     * 따라서 입력 검증보다 인증이 먼저라는 순서(FR-009)도 필터체인이 구조적으로 보장한다.
     */
    /**
     * @param leftImage  사용자 기준 왼쪽 얼굴이 보이는 측면 사진. <b>선택값</b>이지만 보냈으면 비어 있으면 안 된다
     *                   — 빈 파트를 "없음"으로 넘기면 3장 촬영이 조용히 1장 분석이 된다.
     * @param rightImage 사용자 기준 오른쪽 얼굴이 보이는 측면 사진. 규칙은 {@code leftImage}와 같다.
     * @param sharpness  프론트가 촬영 시점에 계산한 정면 사진 선명도(0.0~1.0). <b>선택값</b> — 안 보내면
     *                   {@code null}로 넘어가고, 추천 계산은 어드민이 설정한 기본값으로 대신한다.
     */
    @PostMapping(value = "/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SkinAnalysisReportResult analyze(@RequestParam("image") MultipartFile image,
                                            @RequestParam(value = "left_image", required = false) MultipartFile leftImage,
                                            @RequestParam(value = "right_image", required = false) MultipartFile rightImage,
                                            @RequestParam(value = "sharpness", required = false) Double sharpness,
                                            @AuthenticationPrincipal AuthenticatedUser user) {
        // 사진·피부 상태를 외부 분석기에 보내기 전에 서버가 현재 버전의 동의를 확인한다.
        // 화면 체크만 믿으면 API 직접 호출로 우회할 수 있다.
        consentGate.requireSkinAnalysisConsents(user.userId());
        validateImage(image, "Please attach a selfie image.");
        if (leftImage != null) {
            validateImage(leftImage, "Please attach a left side photo.");
        }
        if (rightImage != null) {
            validateImage(rightImage, "Please attach a right side photo.");
        }

        SkinImageSet images = new SkinImageSet(
                readBytes(image), readBytesOrNull(leftImage), readBytesOrNull(rightImage));
        return ApiResponse.bare(skinAnalysisService.analyze(images, user.userId(), sharpness));
    }

    /**
     * 비동기 분석 요청. 사진을 private S3에 저장하고 요청 소유권을 DB에 기록한 뒤
     * {@code skin.analysis.requested.v1}을 발행한다. 결과는 상태 조회({@code GET /analysis-requests/{requestId}})를 폴링해 받는다.
     * 사진은 3장 필수다 — 1장으로 보내면 워커가 INVALID_REQUEST 로 실패시키므로 S3·Kafka 를 쓰기 전에 400 으로 알린다.
     */
    @PostMapping(value = "/analysis-requests", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SkinAnalysisRequestResult> requestAnalysis(
            @RequestParam("image") MultipartFile image,
            @RequestParam(value = "left_image", required = false) MultipartFile leftImage,
            @RequestParam(value = "right_image", required = false) MultipartFile rightImage,
            @RequestParam(value = "sharpness", required = false) Double sharpness,
            @AuthenticationPrincipal AuthenticatedUser user) {
        consentGate.requireSkinAnalysisConsents(user.userId());
        validateImage(image, "Please attach a selfie image.");
        validateImage(leftImage, "Please attach all three photos: front, left side, and right side.");
        validateImage(rightImage, "Please attach all three photos: front, left side, and right side.");

        SkinImageSet images = new SkinImageSet(readBytes(image), readBytes(leftImage), readBytes(rightImage));
        return ResponseEntity.accepted()
                .body(skinAnalysisRequestService.request(images, user.userId(), sharpness));
    }

    /** 회원 웹이 얼굴 사진을 S3로 직접 올릴 수 있는 짧은 수명의 PUT URL 세 개를 발급한다. */
    @PostMapping("/analysis-uploads")
    public SkinImageUploadResult prepareAnalysisUpload(
            @AuthenticationPrincipal AuthenticatedUser user) {
        consentGate.requireSkinAnalysisConsents(user.userId());
        return ApiResponse.bare(skinAnalysisRequestService.prepareUpload(user.userId()));
    }

    /** S3 직접 업로드가 끝난 뒤 작은 JSON만 받아 기존 DB 저장·Kafka 분석 흐름을 시작한다. */
    @PostMapping(value = "/analysis-requests", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<SkinAnalysisRequestResult> requestUploadedAnalysis(
            @Valid @RequestBody UploadedAnalysisRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        consentGate.requireSkinAnalysisConsents(user.userId());
        return ResponseEntity.accepted()
                .body(skinAnalysisRequestService.requestUploaded(
                        request.uploadId(), user.userId(), request.sharpness()));
    }

    /**
     * 광고 유입 비회원의 일회성 분석(공개). 현재 버전의 사진 분석 동의가 없으면 분석기를 부르지 않는다.
     * 사진은 정면·왼쪽·오른쪽 3장 필수다(회원 경로의 "1장 또는 3장"과 다르다).
     * 사진·결과는 저장하지 않고, 로그인 뒤 저장용 {@code claimToken} 과 {@code analysisId} 를 함께 준다.
     */
    @PostMapping(value = "/guest-analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public GuestSkinAnalysisResult guestAnalyze(
            @RequestParam("image") MultipartFile image,
            @RequestParam(value = "left_image", required = false) MultipartFile leftImage,
            @RequestParam(value = "right_image", required = false) MultipartFile rightImage,
            @RequestParam(value = "consentAccepted", defaultValue = "false") boolean consentAccepted,
            @RequestParam(value = "consentVersion", required = false) String consentVersion) {
        if (!consentAccepted || !guestConsentVersion.equals(consentVersion)) {
            throw new IllegalArgumentException("Please review and accept the current photo analysis notice.");
        }
        // 비회원은 3장 필수 — 자체 모델(동기 HTTP)이 정면·왼쪽·오른쪽을 모두 요구한다. 모델까지 가기 전에 400 으로 알린다.
        validateImage(image, "Please attach a selfie image.");
        validateImage(leftImage, "Please attach all three photos: front, left side, and right side.");
        validateImage(rightImage, "Please attach all three photos: front, left side, and right side.");

        SkinImageSet images = new SkinImageSet(readBytes(image), readBytes(leftImage), readBytes(rightImage));
        return ApiResponse.bare(guestSkinAnalysisService.analyze(images));
    }

    /** 비회원 분석을 로그인한 회원의 리포트로 저장한다. 회원의 현재 피부 분석 동의를 다시 확인한다. 티켓은 1회용이다(재사용 409). */
    @PostMapping("/guest-analyze/claim")
    public SkinAnalysisReportResult claimGuestAnalysis(@Valid @RequestBody GuestAnalysisClaimRequest request,
                                                       @AuthenticationPrincipal AuthenticatedUser user) {
        consentGate.requireSkinAnalysisConsents(user.userId());
        return ApiResponse.bare(guestSkinAnalysisService.claim(request.claimToken(), user.userId()));
    }

    private void validateImage(MultipartFile image, String missingMessage) {
        if (image == null || image.isEmpty()) {
            throw new IllegalArgumentException(missingMessage);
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

    private byte[] readBytesOrNull(MultipartFile image) {
        return image == null ? null : readBytes(image);
    }
}
