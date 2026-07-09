package com.seoulection.skin.presentation;

import com.seoulection.skin.application.SkinAnalysisService;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.repository.SkinAnalysisRawRepository;
import com.seoulection.skin.domain.repository.SkinReportRepository;
import com.seoulection.skin.infrastructure.analyzer.MockSkinAnalyzer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 셀카 분석 엔드포인트 웹 계층 테스트.
 * MockSkinAnalyzer는 의존성이 없는 실제 구현이라 모킹 없이 그대로 주입한다.
 * 저장소는 도메인 포트를 @MockitoBean으로 채운다(구현 어댑터는 슬라이스에 필요 없음).
 */
@WebMvcTest(SkinAnalysisController.class)
@Import({SkinAnalysisService.class, MockSkinAnalyzer.class})
class SkinAnalysisControllerTest {

    @Autowired
    MockMvc mockMvc;

    // 컨트롤러 → 서비스 → 저장소 포트 의존을 채우는 더미. Mock 분석기는 원본이 없어 원본 저장은
    // 호출되지 않고, 리포트 저장은 호출되지만 반환값을 안 쓰므로 스텁 없이 빈 존재만으로 충분하다.
    @MockitoBean
    SkinAnalysisRawRepository rawRepository;

    @MockitoBean
    SkinReportRepository skinReportRepository;

    @Test
    @DisplayName("셀카를 올리면 피부 리포트(타입+점수+고민)를 반환한다")
    void analyze_returnsReport() throws Exception {
        MockMultipartFile selfie = new MockMultipartFile(
                "image", "selfie.jpg", "image/jpeg", "fake-image-bytes".getBytes());
        when(skinReportRepository.save(any(SkinReport.class)))
                .thenAnswer(invocation -> {
                    SkinReport report = invocation.getArgument(0);
                    return new SkinReport(1L, report.userId(), report.rawId(), report.skinType(), report.skinTypeCode(),
                            report.categories(), report.topConcerns(), report.analyzedAt());
                });

        mockMvc.perform(multipart("/api/v1/skin/analyze").file(selfie).sessionAttr("userId", 1L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skinReportId").value(1))
                .andExpect(jsonPath("$.skinType").isNotEmpty())
                .andExpect(jsonPath("$.skinTypeCode").isNotEmpty())
                .andExpect(jsonPath("$.categories.length()").value(11))
                .andExpect(jsonPath("$.categories[0].key").value("water_score"))
                .andExpect(jsonPath("$.topConcerns.length()").value(3))
                .andExpect(jsonPath("$.analyzedAt").isNotEmpty());
    }

    @Test
    @DisplayName("이미지가 아닌 파일은 400을 반환한다")
    void analyze_rejectsNonImage() throws Exception {
        MockMultipartFile notImage = new MockMultipartFile(
                "image", "doc.txt", "text/plain", "hello".getBytes());

        mockMvc.perform(multipart("/api/v1/skin/analyze").file(notImage).sessionAttr("userId", 1L))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("로그인 세션이 없으면 401을 반환한다")
    void analyze_requiresLogin() throws Exception {
        MockMultipartFile selfie = new MockMultipartFile(
                "image", "selfie.jpg", "image/jpeg", "fake-image-bytes".getBytes());

        // 세션 없이 호출 → 인증 체크가 입력 검증보다 먼저 걸린다
        mockMvc.perform(multipart("/api/v1/skin/analyze").file(selfie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }
}
