package com.seoulection.skin.presentation;

import com.seoulection.configuration.security.UnauthenticatedException;
import com.seoulection.configuration.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.configuration.security.ApiResponseErrorWriter;
import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.configuration.security.JwtAuthenticationFilter;
import com.seoulection.config.SecurityConfig;
import com.seoulection.configuration.security.TokenVerifier;
import com.seoulection.skin.application.ConsentGate;
import com.seoulection.skin.application.SkinAnalysisService;
import com.seoulection.skin.application.SkinScoreCombiner;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.repository.SkinAnalysisRawRepository;
import com.seoulection.common.ratelimit.RateLimiter;
import com.seoulection.skin.domain.repository.SkinReportRepository;
import com.seoulection.skin.infrastructure.analyzer.MockSkinAnalyzer;
import com.seoulection.survey.application.SurveyFeatureResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 셀카 분석 엔드포인트 웹 계층 테스트 — <b>보호 엔드포인트</b>.
 *
 * <p>MockSkinAnalyzer는 의존성이 없는 실제 구현이라 모킹 없이 그대로 주입한다.
 * 저장소는 도메인 포트를 {@code @MockitoBean}으로 채운다.
 *
 * <p><b>⚠️ Boot 4의 {@code @WebMvcTest}는 Security 자동설정을 안 불러온다</b>(likely-mistakes #11).
 * 명시적으로 끌어오지 않으면 이 테스트는 <b>인증이 없는 세계에서 전부 통과</b>해 버린다 —
 * "토큰 없이 호출하면 401"이 아니라 "토큰 없이 호출해도 200"이 되는데, 그걸 검증하는 테스트가 없으면 모른다.
 */
@WebMvcTest(SkinAnalysisController.class)
@Import({SkinAnalysisService.class, MockSkinAnalyzer.class,
        SecurityConfig.class, JwtAuthenticationFilter.class,
        ApiResponseAuthenticationEntryPoint.class, ApiResponseErrorWriter.class})
@ImportAutoConfiguration({SecurityAutoConfiguration.class, SecurityFilterAutoConfiguration.class})
class SkinAnalysisControllerTest {

    private static final String VALID_TOKEN = "valid-access-token";

    @Autowired
    MockMvc mockMvc;

    /** 실제 JWT 검증은 NimbusTokenIssuerTest가 다룬다. 여기선 "검증을 통과한 토큰"만 흉내 낸다. */
    @MockitoBean
    TokenVerifier tokenVerifier;

    @MockitoBean
    SkinAnalysisRawRepository rawRepository;

    @MockitoBean
    SkinReportRepository skinReportRepository;

    @MockitoBean
    SurveyFeatureResolver surveyFeatureResolver;

    @MockitoBean
    SkinScoreCombiner skinScoreCombiner;

    /**
     * Redis에 붙는 구현이라 슬라이스에서는 모킹한다({@code MockSkinAnalyzer}와 달리 외부 의존이 있다).
     * <b>여기서는 항상 통과시킨다</b> — 이 클래스가 검증하는 것은 인증 경계와 입력 검증이고,
     * 횟수 제한이 실제로 걸리는지는 {@code AnalyzeRateLimitIntegrationTest}가 진짜 Redis로 확인한다.
     *
     * <p>⚠️ 빈이 없으면 {@code SkinAnalysisService} 생성이 실패해 <b>컨텍스트 로딩 단계에서</b>
     * 이 클래스의 테스트가 전부 죽는다(likely-mistakes #16e).
     */
    @MockitoBean
    RateLimiter rateLimiter;

    @MockitoBean
    ConsentGate consentGate;

    @BeforeEach
    void setUp() {
        when(surveyFeatureResolver.resolve(org.mockito.ArgumentMatchers.anyLong()))
                .thenReturn(com.seoulection.survey.application.dto.result.SurveyDerivedInput.of(
                        java.util.List.of(), java.util.List.of()));
        when(skinScoreCombiner.combine(org.mockito.ArgumentMatchers.anyList(),
                org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(rateLimiter.tryConsume(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new RateLimiter.Decision(true, java.time.Duration.ZERO));
        when(tokenVerifier.verify(VALID_TOKEN)).thenReturn(
                new AuthenticatedUser(1L, "token-id-1", java.time.Instant.now().plusSeconds(1800)));
        // 그 외 어떤 토큰이든(위조·만료·취소) 검증 실패 — 사유를 구분하지 않는다.
        when(tokenVerifier.verify(org.mockito.ArgumentMatchers.argThat(t -> !VALID_TOKEN.equals(t))))
                .thenThrow(new UnauthenticatedException("로그인이 필요합니다."));
    }

    private MockMultipartFile selfie() {
        return new MockMultipartFile("image", "selfie.jpg", "image/jpeg", "fake-image-bytes".getBytes());
    }

    @Test
    @DisplayName("유효한 토큰으로 셀카를 올리면 피부 리포트를 반환한다")
    void analyze_returnsReport() throws Exception {
        when(skinReportRepository.save(any(SkinReport.class)))
                .thenAnswer(invocation -> {
                    SkinReport report = invocation.getArgument(0);
                    return new SkinReport(1L, report.userId(), report.rawId(), report.skinType(), report.skinTypeCode(),
                            report.categories(), report.topConcerns(), report.analyzedAt(), report.photoSharpness());
                });

        mockMvc.perform(multipart("/api/v1/skin/analyze").file(selfie())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skinReportId").value(1))
                .andExpect(jsonPath("$.skinType").isNotEmpty())
                .andExpect(jsonPath("$.skinTypeCode").isNotEmpty())
                .andExpect(jsonPath("$.categories.length()").value(10))
                .andExpect(jsonPath("$.categories[0].key").value("water_score"))
                .andExpect(jsonPath("$.topConcerns.length()").value(3))
                .andExpect(jsonPath("$.analyzedAt").isNotEmpty());
    }

    @Test
    @DisplayName("선명도는 선택값 — 보내면 리포트에 그대로 저장되고, 안 보내면 null로 저장된다")
    void analyze_sharpnessIsOptional() throws Exception {
        org.mockito.ArgumentCaptor<SkinReport> captor = org.mockito.ArgumentCaptor.forClass(SkinReport.class);
        when(skinReportRepository.save(captor.capture()))
                .thenAnswer(invocation -> {
                    SkinReport report = invocation.getArgument(0);
                    return new SkinReport(1L, report.userId(), report.rawId(), report.skinType(), report.skinTypeCode(),
                            report.categories(), report.topConcerns(), report.analyzedAt(), report.photoSharpness());
                });

        mockMvc.perform(multipart("/api/v1/skin/analyze").file(selfie())
                        .param("sharpness", "0.82")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN))
                .andExpect(status().isOk());
        mockMvc.perform(multipart("/api/v1/skin/analyze").file(selfie())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN))
                .andExpect(status().isOk());

        then(skinReportRepository).should(org.mockito.Mockito.times(2)).save(any());
        assertThat(captor.getAllValues().get(0).photoSharpness()).isEqualTo(0.82);
        assertThat(captor.getAllValues().get(1).photoSharpness()).isNull();
    }

    @Test
    @DisplayName("이미지가 아닌 파일은 400을 반환한다 (인증은 통과한 뒤의 입력 검증)")
    void analyze_rejectsNonImage() throws Exception {
        MockMultipartFile notImage = new MockMultipartFile(
                "image", "doc.txt", "text/plain", "hello".getBytes());

        mockMvc.perform(multipart("/api/v1/skin/analyze").file(notImage)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("★ 토큰이 없으면 401 — 200이 나오면 Security가 아예 안 걸린 것이다")
    void analyze_withoutToken_returns401() throws Exception {
        mockMvc.perform(multipart("/api/v1/skin/analyze").file(selfie()))
                .andExpect(status().isUnauthorized())
                // 상태코드만 보면 안 된다. EntryPoint가 없으면 401은 나오되 본문이 Boot 기본 형식이라
                // ApiResponse 규약이 깨진다 — 그건 아래 두 줄로만 잡힌다(likely-mistakes #12).
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("인증 검사가 입력 검증보다 먼저다 — 토큰도 이미지도 없으면 400이 아니라 401")
    void analyze_authBeforeValidation() throws Exception {
        // 미인증 사용자에게 "이미지를 첨부하라"는 입력 검증 결과를 알려주지 않는다(FR-009).
        mockMvc.perform(multipart("/api/v1/skin/analyze"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("위조된 토큰도 무토큰과 똑같은 401 응답 (사유가 구별되지 않는다)")
    void analyze_forgedToken_indistinguishable() throws Exception {
        mockMvc.perform(multipart("/api/v1/skin/analyze").file(selfie())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer forged-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("Bearer 접두사가 없는 헤더는 401 (500으로 새지 않는다)")
    void analyze_malformedHeader_returns401() throws Exception {
        mockMvc.perform(multipart("/api/v1/skin/analyze").file(selfie())
                        .header(HttpHeaders.AUTHORIZATION, VALID_TOKEN)) // "Bearer " 없음
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }
}
