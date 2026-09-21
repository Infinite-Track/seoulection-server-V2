package com.seoulection.survey.adapter.in.web;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.survey.application.service.SurveyService;
import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import com.seoulection.survey.application.dto.result.MySurveyResult;
import com.seoulection.survey.application.dto.result.SurveyQuestionsResult;
import com.seoulection.survey.application.dto.result.SurveyResult;
import com.seoulection.survey.adapter.in.web.dto.SurveySubmitRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 자가응답 설문 API. {@code GET /questions}만 공개고 나머지(제출·내 응답 조회)는 <b>보호 엔드포인트</b>(로그인 필수)다
 * — 문항은 관리자가 만든 공개 가능한 데이터지만 답변(회피 문항)은 임신·수유·성분 알레르기가 담기는 개인정보라서다.
 */
@RestController
@RequestMapping("/api/v1/survey")
@RequiredArgsConstructor
public class SurveyController {

    private final SurveyService surveyService;

    /**
     * 설문 제출/교체. 웹 request를 command로 번역하며 인증 주체의 {@code userId}를 주입한다(application은 웹 타입을 모른다).
     */
    @PostMapping
    public SurveyResult submit(@Valid @RequestBody SurveySubmitRequest request,
                               @AuthenticationPrincipal AuthenticatedUser user) {
        List<SubmitSurveyCommand.AnswerInput> answers = request.answers().stream()
                .map(a -> new SubmitSurveyCommand.AnswerInput(a.questionKey(), a.codes()))
                .toList();
        SubmitSurveyCommand command = new SubmitSurveyCommand(user.userId(), request.avoidances(), answers);
        return ApiResponse.bare(surveyService.submit(command));
    }

    /**
     * 내 설문 조회. 미제출은 404가 아니라 {@code 200 + {"response": null}}(skin/me 패턴).
     * {@code bare}라 {@code ApiResponse} 봉투 없이 {@code {response: …|null}}을 그대로 반환한다.
     */
    @GetMapping("/me")
    public MySurveyResult mySurvey(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.bare(surveyService.findMine(user.userId()));
    }

    /**
     * 설문 문항·선택지 조회 — 프론트가 문구를 하드코딩하지 않고 여기서 받는다(관리자 수정 반영 경로).
     *
     * <p><b>공개 엔드포인트다</b>({@code SecurityConfig}가 {@code permitAll()}). 광고 유입 흐름이
     * 설문 → 가입 → 촬영 순이라 가입 전에 문항이 보여야 한다. 열린 건 문항(마스터 데이터)뿐이고,
     * 답변 제출(POST)과 조회(GET /me)는 여전히 회원 전용이다.
     */
    @GetMapping("/questions")
    public SurveyQuestionsResult questions() {
        return ApiResponse.bare(surveyService.findQuestions());
    }
}
