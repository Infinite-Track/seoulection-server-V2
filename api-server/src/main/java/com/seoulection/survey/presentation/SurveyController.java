package com.seoulection.survey.presentation;

import com.seoulection.common.ApiResponse;
import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.survey.application.SurveyService;
import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import com.seoulection.survey.application.dto.result.MySurveyResult;
import com.seoulection.survey.application.dto.result.SurveyResult;
import com.seoulection.survey.presentation.dto.request.SurveySubmitRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 자가응답 설문 API — <b>보호 엔드포인트</b>(로그인 필수). 인증은 Security 필터가 끝내므로 여기 도달했다는 것 자체가
 * 유효한 토큰을 가졌다는 뜻이다.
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
        SubmitSurveyCommand command = new SubmitSurveyCommand(
                user.userId(), request.avoidances(), request.concerns());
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
}
