package com.seoulection.configuration.security;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.experiment.GuestRecommendationExperiment;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 이 서비스의 <b>진입 흐름 계약</b>을 못박는다: 설문 문항까지는 누구나, 그 뒤로는 회원만.
 *
 * <p><b>왜 이 테스트가 필요한가:</b> 2026-08-05에 미가입 방문자에게 신원(게스트 토큰)을 주고
 * 설문 답변·피부 리포트를 24시간 Redis 세션에 보관하는 구조를 만들었다가 <b>개인정보 위험 때문에
 * 되돌렸다.</b> 설문에는 임신·수유·성분 알레르기가 포함되는데, 신원 없는 사람의 그런 답변을 서버에
 * 보관할 실익이 없다고 판단했다. 되돌린 결정은 코드에 흔적이 남지 않으므로 — 없어진 것은 보이지 않는다 —
 * <b>경계 자체를 테스트로 고정</b>해 다시 열리는 것을 막는다.
 *
 * <p>{@code @SpringBootTest}인 이유는 likely-mistakes #11 — Boot 4의 {@code @WebMvcTest}는 Security
 * 자동설정을 안 불러와 "무엇이 실제로 보호되는가"를 슬라이스로 물으면 답을 믿을 수 없다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MemberOnlyAnalysisBoundaryTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    GuestRecommendationExperiment guestRecommendationExperiment;

    @Test
    @DisplayName("설문 문항은 토큰 없이 열린다 — 가입 전에 설문 화면이 떠야 유입 흐름이 성립한다")
    void surveyQuestions_arePublic() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/survey/questions")).andReturn();

        assertThat(result.getResponse().getStatus())
                .as("401이면 비회원이 설문 화면조차 볼 수 없다")
                .isNotEqualTo(401);
    }

    @Test
    @DisplayName("🔴 설문 답변 제출은 회원만 — 미가입자의 답변은 서버에 저장하지 않는다")
    void surveySubmission_requiresMembership() throws Exception {
        // 임신·수유·성분 알레르기가 담기는 요청이다. 여기가 열리면 신원 없는 사람의
        // 건강 관련 답변이 서버에 쌓인다 — 되돌린 이유가 정확히 그것이다.
        mockMvc.perform(post("/api/v1/survey")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":[],"answers":[]}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("🔴 피부 분석은 회원만 — 200이 나오면 유료 API가 신원 없이 열린 것이다")
    void skinAnalysis_requiresMembership() throws Exception {
        long reportsBefore = countSkinReports();

        // ⚠️ "401이 나오나"가 아니라 "200이 나오면 안 되는데 200인가"를 본다.
        //    Security가 아예 안 걸리면 200이 나오지 401이 아니다.
        mockMvc.perform(multipart("/api/v1/skin/analyze")
                        .file(new MockMultipartFile("image", "selfie.jpg",
                                MediaType.IMAGE_JPEG_VALUE, "fake".getBytes())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));

        assertThat(countSkinReports())
                .as("거부됐으면 리포트가 생겨서도 안 된다")
                .isEqualTo(reportsBefore);
    }

    @Test
    @DisplayName("내 설문·내 리포트 조회도 회원만 — 남의 것을 볼 경로가 열리면 안 된다")
    void myDataEndpoints_requireMembership() throws Exception {
        for (String path : new String[]{"/api/v1/survey/me", "/api/v1/skin/me"}) {
            mockMvc.perform(get(path))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
        }
    }

    @Test
    @DisplayName("★ test 배정의 비회원 설문 추천만 공개되고 답은 저장하지 않는다")
    void guestSurveyRecommend_testVariantIsPublic_andNeverPersistsAnswers() throws Exception {
        // survey/questions와 달리 이건 POST고 개인 답변(avoidances 포함)을 담는데도 공개다.
        // 되돌린 게스트 구조와 다른 점은 딱 하나 — 이 답이 survey_answer에 절대 안 남는다는 것.
        long answersBefore = countSurveyAnswers();

        given(guestRecommendationExperiment.evaluate("anon-test"))
                .willReturn(new GuestRecommendationExperiment.Assignment(
                        GuestRecommendationExperiment.Variant.TEST
                ));

        MvcResult result = mockMvc.perform(post("/api/v1/products/guest-recommend")
                        .header("X-PostHog-Distinct-Id", "anon-test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":["PREGNANT"],"answers":[]}"""))
                .andReturn();

        assertThat(result.getResponse().getStatus())
                .as("401이면 비회원이 설문만으로는 추천을 아예 못 받는다")
                .isNotEqualTo(401);
        assertThat(countSurveyAnswers())
                .as("답을 저장 안 하는 게 이 공개 경로가 안전한 이유다 — 저장됐으면 실패다")
                .isEqualTo(answersBefore);
    }

    @Test
    @DisplayName("control로 배정되면 비회원 추천은 회원 전용으로 닫힌다")
    void guestSurveyRecommend_controlVariantRequiresLogin() throws Exception {
        given(guestRecommendationExperiment.evaluate("anon-control"))
                .willReturn(GuestRecommendationExperiment.Assignment.control());

        mockMvc.perform(post("/api/v1/products/guest-recommend")
                        .header("X-PostHog-Distinct-Id", "anon-control")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":[],"answers":[]}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code")
                        .value("GUEST_RECOMMENDATION_LOGIN_REQUIRED"));
    }

    @Test
    @DisplayName("★ 미가입자에게 신원을 발급하는 경로가 없다 — 게스트 토큰 구조를 되돌린 결과다")
    void noGuestIdentityEndpoint() throws Exception {
        // 되돌린 구조에서는 POST /auth/guest가 자격 검증 없이 토큰을 내줬다.
        // 그 경로가 되살아나면 "신원 없는 사람의 데이터를 서버에 두지 않는다"가 다시 무너진다.
        MvcResult result = mockMvc.perform(post("/api/v1/auth/guest")).andReturn();

        assertThat(result.getResponse().getStatus())
                .as("게스트 발급 엔드포인트가 존재하면 안 된다(200이면 되살아난 것이다)")
                .isNotEqualTo(200);
    }

    private long countSkinReports() {
        Long count = jdbc.queryForObject("SELECT count(*) FROM skin_report", Long.class);
        return count == null ? 0L : count;
    }

    private long countSurveyAnswers() {
        Long count = jdbc.queryForObject("SELECT count(*) FROM survey_answer", Long.class);
        return count == null ? 0L : count;
    }
}
