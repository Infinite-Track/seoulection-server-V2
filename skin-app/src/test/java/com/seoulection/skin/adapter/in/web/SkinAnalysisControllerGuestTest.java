package com.seoulection.skin.adapter.in.web;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.skin.application.port.out.ConsentGate;
import com.seoulection.skin.application.service.GuestSkinAnalysisService;
import com.seoulection.skin.application.service.SkinAnalysisRequestService;
import com.seoulection.skin.application.service.SkinAnalysisService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class SkinAnalysisControllerGuestTest {

    private final GuestSkinAnalysisService guest = mock(GuestSkinAnalysisService.class);
    private final ConsentGate consentGate = mock(ConsentGate.class);
    private final SkinAnalysisRequestService requestService = mock(SkinAnalysisRequestService.class);
    private final SkinAnalysisController controller = new SkinAnalysisController(
            mock(SkinAnalysisService.class), requestService, guest, consentGate);
    private final MockMultipartFile photo = new MockMultipartFile("image", "a.jpg", "image/jpeg", new byte[]{1});
    private final MockMultipartFile left = new MockMultipartFile("left_image", "l.jpg", "image/jpeg", new byte[]{2});
    private final MockMultipartFile right = new MockMultipartFile("right_image", "r.jpg", "image/jpeg", new byte[]{3});

    {
        ReflectionTestUtils.setField(controller, "guestConsentVersion", "1.2");
    }

    @Test
    @DisplayName("🔴 사진 분석 동의가 없거나 옛 버전이면 분석기를 부르지 않는다(400)")
    void consentIsRequiredBeforeAnalyzing() {
        assertThatThrownBy(() -> controller.guestAnalyze(photo, left, right, false, "1.2"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.guestAnalyze(photo, left, right, true, "1.1"))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(guest);
    }

    @Test
    @DisplayName("현재 버전에 동의했고 3장이 다 있으면 분석한다")
    void analyzesWithCurrentConsent() {
        controller.guestAnalyze(photo, left, right, true, "1.2");

        verify(guest).analyze(any());
    }

    @Test
    @DisplayName("★ 비회원은 3장 필수 — 측면이 하나라도 없으면 분석기를 부르지 않는다(400). 자체 모델이 세 방향을 모두 요구한다")
    void requiresAllThreePhotos() {
        assertThatThrownBy(() -> controller.guestAnalyze(photo, null, null, true, "1.2"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.guestAnalyze(photo, left, null, true, "1.2"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.guestAnalyze(photo, null, right, true, "1.2"))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(guest);
    }

    @Test
    @DisplayName("★ 회원 비동기 분석도 3장 필수 — 측면이 없으면 요청을 만들지 않는다(400). 워커가 세 방향을 모두 요구한다")
    void memberAsyncRequiresAllThreePhotos() {
        var member = new AuthenticatedUser(7L, "token", Instant.now().plusSeconds(60));

        assertThatThrownBy(() -> controller.requestAnalysis(photo, null, null, null, member))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.requestAnalysis(photo, left, null, null, member))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(requestService);

        controller.requestAnalysis(photo, left, right, null, member);
        verify(requestService).request(any(), org.mockito.ArgumentMatchers.eq(7L), org.mockito.ArgumentMatchers.isNull());
    }

    @Test
    @DisplayName("S3 직접 업로드 URL 발급과 uploadId 제출 모두 회원 동의를 확인한다")
    void directUploadFlowRequiresMemberConsent() {
        var member = new AuthenticatedUser(7L, "token", Instant.now().plusSeconds(60));

        controller.prepareAnalysisUpload(member);
        controller.requestUploadedAnalysis(
                new SkinAnalysisController.UploadedAnalysisRequest("3e5c8f9f-8946-4b46-a018-624ef4bd939b", 0.91),
                member);

        verify(consentGate, org.mockito.Mockito.times(2)).requireSkinAnalysisConsents(7L);
        verify(requestService).prepareUpload(7L);
        verify(requestService).requestUploaded(
                "3e5c8f9f-8946-4b46-a018-624ef4bd939b", 7L, 0.91);
    }

    @Test
    @DisplayName("저장(claim)은 회원의 현재 피부 분석 동의를 먼저 확인한다")
    void claimRequiresMemberConsent() {
        doThrow(new IllegalStateException("no consent")).when(consentGate).requireSkinAnalysisConsents(7L);

        assertThatThrownBy(() -> controller.claimGuestAnalysis(
                new SkinAnalysisController.GuestAnalysisClaimRequest("t"),
                new AuthenticatedUser(7L, "token", Instant.now().plusSeconds(60))))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(guest);
    }
}
