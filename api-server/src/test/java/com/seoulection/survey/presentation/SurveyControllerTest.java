package com.seoulection.survey.presentation;

import com.seoulection.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 설문 제출·조회 엔드포인트 — <b>진짜 토큰과 진짜 Postgres</b>로 끝까지 확인한다.
 *
 * <p>슬라이스({@code @WebMvcTest})를 쓰지 않는 이유: Boot 4의 웹 슬라이스는 security 자동설정을
 * 하나도 안 불러와서, 인증이 <b>안 걸린 채로 초록불</b>이 난다(likely-mistakes #11).
 * {@code TokenVerifier}를 {@code @MockitoBean}으로 갈아끼우지도 않는다 — 그 빈은 {@code TokenIssuer}까지
 * 겸하는 단일 빈이라 mock으로 덮으면 {@code AuthService} 주입이 깨져 컨텍스트가 안 뜬다.
 * 그래서 {@code MyPageIntegrationTest}처럼 실제 signup→login으로 진짜 액세스 토큰을 발급받아 태운다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SurveyControllerTest {

    private static final String PASSWORD = "pw123456";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private String accessToken;

    @BeforeEach
    void signUpAndLogin() throws Exception {
        accessToken = signUpAndLoginFreshUser();
    }

    // ── 제출 (POST /api/v1/survey) — bare 반환이라 봉투 없음: $.* (not $.data.*) ──

    @Test
    @DisplayName("유효한 토큰으로 제출하면 200 + bare 결과, 회피 배열은 선언 순서로 정규화된다")
    void submit_authenticated_returnsBareResult() throws Exception {
        // 뒤섞어 넣어도 응답은 선언 순서(PREGNANT → FRAGRANCE_ALLERGY)
        mockMvc.perform(post("/api/v1/survey")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":["FRAGRANCE_ALLERGY","PREGNANT"],
                                 "answers":[{"questionKey":"WATER_DIRECT","codes":["WATER_VERY_DRY"]}]}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avoidances[0]").value("PREGNANT"))
                .andExpect(jsonPath("$.avoidances[1]").value("FRAGRANCE_ALLERGY"))
                .andExpect(jsonPath("$.answers[0].questionKey").value("WATER_DIRECT"))
                .andExpect(jsonPath("$.answers[0].codes[0]").value("WATER_VERY_DRY"))
                .andExpect(jsonPath("$.submittedAt").isNotEmpty());
    }

    @Test
    @DisplayName("★ 토큰 없이 제출하면 401 — 200이 나오면 Security가 아예 안 걸린 것이다")
    void submit_withoutToken_returns401() throws Exception {
        mockMvc.perform(post("/api/v1/survey")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":[],"answers":[]}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("NONE + 다른 항목 동시 선택은 단독 선택(exclusive) 위반 → 400 INVALID_INPUT")
    void submit_noneWithOthers_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/survey")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":["NONE","PREGNANT"],"answers":[]}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("★ 선택지 마스터에 없는 코드는 400 INVALID_INPUT (500으로 새지 않는다 — T010)")
    void submit_unknownCode_returns400NotF500() throws Exception {
        // 선택지가 enum이던 시절엔 Jackson 역직렬화가 막던 자리다. 지금은 카탈로그 검증이 막는다 —
        // 방어선이 옮겨갔을 뿐 응답 계약(400 INVALID_INPUT)은 같아야 한다.
        mockMvc.perform(post("/api/v1/survey")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":["FOO"],"answers":[]}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("★ AVOIDANCE는 answers가 아니라 avoidances로만 받는다 — 섞으면 400")
    void submit_avoidanceInsideAnswers_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/survey")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":[],"answers":[{"questionKey":"AVOIDANCE","codes":["NONE"]}]}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("answers 빈 배열 제출은 허용 → 200 (@NotEmpty가 아니라 @NotNull)")
    void submit_emptyAnswers_returns200() throws Exception {
        mockMvc.perform(post("/api/v1/survey")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":["NONE"],"answers":[]}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answers").isEmpty());
    }

    // ── 조회 (GET /me) — bare 반환이라 봉투 없음: $.response.* (not $.data.*) ──

    @Test
    @DisplayName("제출 후 조회하면 200 + $.response 에 넣은 값이 재현된다 (bare — 봉투 없음)")
    void mySurvey_afterSubmit_reproducesResponse() throws Exception {
        mockMvc.perform(post("/api/v1/survey")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":["PREGNANT"],
                                 "answers":[{"questionKey":"WATER_DIRECT","codes":["WATER_VERY_DRY"]},
                                            {"questionKey":"OILY_INTENSITY_DIRECT","codes":["OILY_T_ZONE"]}]}"""))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/survey/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.avoidances[0]").value("PREGNANT"))
                // answers 배열 순서는 문항 노출 순서(WATER_DIRECT sortOrder 2 < OILY_INTENSITY_DIRECT sortOrder 4)
                .andExpect(jsonPath("$.response.answers[0].questionKey").value("WATER_DIRECT"))
                .andExpect(jsonPath("$.response.answers[0].codes[0]").value("WATER_VERY_DRY"))
                .andExpect(jsonPath("$.response.answers[1].questionKey").value("OILY_INTENSITY_DIRECT"))
                .andExpect(jsonPath("$.response.answers[1].codes[0]").value("OILY_T_ZONE"))
                .andExpect(jsonPath("$.response.submittedAt").isNotEmpty());
    }

    @Test
    @DisplayName("제출한 적 없는 사용자 조회는 200 + $.response 필드 생략 (오류 아님, skin/me 패턴)")
    void mySurvey_neverSubmitted_returnsNullResponse() throws Exception {
        // 방금 새로 가입한 사용자(=설문 낸 적 없음)의 토큰으로 조회.
        String freshUser = signUpAndLoginFreshUser();

        mockMvc.perform(get("/api/v1/survey/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + freshUser))
                .andExpect(status().isOk())
                // null 필드는 직렬화에서 생략된다(MySurveyResult(null) → $.response 키 자체가 없음). skin/me의 $.report 선례와 동일.
                .andExpect(jsonPath("$.response").doesNotExist());
    }

    @Test
    @DisplayName("★ 토큰 없이 조회하면 401 — 200이 나오면 Security가 아예 안 걸린 것이다")
    void mySurvey_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/survey/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    // ── 문항·선택지 조회 (GET /questions) — 관리자 수정이 사용자에게 닿는 경로 ──

    @Test
    @DisplayName("문항 조회는 시드된 15개 문항과 활성 선택지를 sortOrder 순으로 내려준다")
    void questions_returnsSeededQuestionsInOrder() throws Exception {
        mockMvc.perform(get("/api/v1/survey/questions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions.length()").value(16))
                .andExpect(jsonPath("$.questions[0].key").value("AVOIDANCE"))
                .andExpect(jsonPath("$.questions[0].title").isNotEmpty())
                .andExpect(jsonPath("$.questions[0].tier").value("CORE"))
                .andExpect(jsonPath("$.questions[0].options[0].code").value("PREGNANT"))
                .andExpect(jsonPath("$.questions[0].options[0].label").isNotEmpty())
                .andExpect(jsonPath("$.questions[0].options[0].exclusive").value(false))
                // 프론트가 배타 토글을 code 하드코딩 없이 구현할 수 있어야 한다.
                .andExpect(jsonPath("$.questions[0].options[?(@.code == 'NONE')].exclusive").value(true))
                // AVOIDANCE만 "응답하지 않음"(비공개 의사) 선택지를 가진다 — NONE(적극적 확인)과는 별개 코드.
                .andExpect(jsonPath("$.questions[0].options[?(@.code == 'PREFER_NOT_TO_SAY')]").exists())
                .andExpect(jsonPath("$.questions[0].options[?(@.code == 'PREFER_NOT_TO_SAY')].exclusive").value(true))
                .andExpect(jsonPath("$.questions[1].key").value("WATER_DIRECT"))
                .andExpect(jsonPath("$.questions[1].tier").value("CORE"))
                .andExpect(jsonPath("$.questions[1].options[0].code").value("WATER_VERY_DRY"))
                .andExpect(jsonPath("$.questions[1].options.length()").value(4))
                .andExpect(jsonPath("$.questions[2].key").value("ROUGH_DIRECT"))
                .andExpect(jsonPath("$.questions[2].options.length()").value(4))
                .andExpect(jsonPath("$.questions[?(@.key == 'PORES_SITUATIONAL')]").isEmpty())
                .andExpect(jsonPath("$.questions[3].key").value("OILY_INTENSITY_DIRECT"))
                .andExpect(jsonPath("$.questions[3].tier").value("CORE"))
                .andExpect(jsonPath("$.questions[3].options.length()").value(4))
                .andExpect(jsonPath("$.questions[4].key").value("SENSITIVITY_DIRECT"))
                .andExpect(jsonPath("$.questions[4].options.length()").value(4))
                .andExpect(jsonPath("$.questions[6].key").value("ROUGH_SITUATIONAL"))
                .andExpect(jsonPath("$.questions[7].key").value("OILY_INTENSITY_SITUATIONAL"))
                .andExpect(jsonPath("$.questions[7].tier").value("CORE"))
                .andExpect(jsonPath("$.questions[7].options.length()").value(4))
                .andExpect(jsonPath("$.questions[8].key").value("SENSITIVITY_SITUATIONAL"))
                .andExpect(jsonPath("$.questions[8].options.length()").value(4))
                .andExpect(jsonPath("$.questions[9].key").value("SKIN_TYPE_CHECK"))
                .andExpect(jsonPath("$.questions[9].tier").value("CORE"))
                .andExpect(jsonPath("$.questions[9].options.length()").value(4))
                // PHOTO_SUBSTITUTE — 사진 분석이 없는 "설문만" 경로에서만 프론트가 물어야 한다.
                .andExpect(jsonPath("$.questions[10].key").value("PORES_DIRECT"))
                .andExpect(jsonPath("$.questions[10].tier").value("PHOTO_SUBSTITUTE"))
                .andExpect(jsonPath("$.questions[10].options.length()").value(4))
                .andExpect(jsonPath("$.questions[11].key").value("BLACKHEAD_DIRECT"))
                .andExpect(jsonPath("$.questions[15].key").value("WRINKLE_DIRECT"))
                .andExpect(jsonPath("$.questions[15].tier").value("PHOTO_SUBSTITUTE"));
    }

    @Test
    @DisplayName("★ 선택지의 점수(value)는 공개 API로 절대 노출되지 않는다")
    void questions_neverExposesOptionValue() throws Exception {
        mockMvc.perform(get("/api/v1/survey/questions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[1].options[0].value").doesNotExist());
    }

    @Test
    @DisplayName("★ 비활성(soft delete) 선택지는 조회에서 빠지고, 제출하면 400 — '삭제'가 실제로 효력을 갖는다")
    void inactiveOption_hiddenFromQuestions_andRejectedOnSubmit() throws Exception {
        // 시드 행을 건드리면 다른 테스트가 오염되므로, 비활성 행을 새로 하나 넣어 검증한다.
        jdbcTemplate.update("""
                insert into survey_option (question_key, code, label, value, sort_order, exclusive, active)
                values ('AVOIDANCE', 'RETIRED_FOR_TEST', 'retired', null, 99, false, false)
                on conflict (question_key, code) do nothing""");

        mockMvc.perform(get("/api/v1/survey/questions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].options[?(@.code == 'RETIRED_FOR_TEST')]").isEmpty());

        mockMvc.perform(post("/api/v1/survey")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":["RETIRED_FOR_TEST"],"answers":[]}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("★ 문항 조회는 토큰 없이 열린다 — 가입 전에 설문 화면이 떠야 유입 흐름이 성립한다")
    void questions_withoutToken_isPublic() throws Exception {
        // 2026-08-05 이전에는 이 경로도 401이었다("기본값이 보호"라는 원칙을 그대로 적용했다).
        // 그런데 광고 유입 흐름이 <b>설문 → 가입 → 촬영</b>이 되면서 뒤집혔다 — 가입 전에 설문을
        // 보여줘야 하는데 문항이 401이면 화면 자체가 뜨지 않는다.
        //
        // ⚠️ 열린 것은 <b>문항(마스터 데이터)뿐</b>이다. 답변 제출(POST /survey)은 여전히 회원 전용이며,
        //    그 경계는 MemberOnlyAnalysisBoundaryTest가 지킨다. 문항은 관리자가 만든 공개 가능한
        //    데이터지만 답변은 임신·수유·성분 알레르기가 담기는 개인정보다.
        mockMvc.perform(get("/api/v1/survey/questions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].key").value("AVOIDANCE"));
    }

    // ── 헬퍼 ───────────────────────────────────────────────────────────

    /** 유니크 이메일로 signup → login 하고 액세스 토큰을 돌려준다. nanoTime 이메일이라 서로 오염되지 않는다. */
    private String signUpAndLoginFreshUser() throws Exception {
        String email = "survey-%s@b.com".formatted(System.nanoTime());
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s","nickname":"설문","ageOver14":true,"birthYear":1998}""".formatted(email, PASSWORD)))
                .andExpect(status().isOk());

        JsonNode tokens = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}""".formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        return tokens.get("accessToken").asString();
    }
}
