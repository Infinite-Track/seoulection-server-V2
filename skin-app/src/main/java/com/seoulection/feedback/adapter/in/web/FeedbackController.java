package com.seoulection.feedback.adapter.in.web;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.feedback.application.service.FeedbackService;
import com.seoulection.feedback.domain.entity.FeedbackSource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/feedback")
@RequiredArgsConstructor
public class FeedbackController {

    private final FeedbackService feedbackService;

    /**
     * @param skinReportId    회원이 보는 리포트 id(선택). 서버가 소유를 확인한다.
     * @param guestAnalysisId 비회원 분석 id(선택, guest-analyze 응답의 analysisId). 로그인 후 저장하면 그 회원에게 이어진다.
     */
    public record FeedbackRequest(@NotNull FeedbackSource source,
                                  @NotBlank @Size(max = 1000) String message,
                                  Long skinReportId,
                                  @Size(max = 64) String guestAnalysisId) {
    }

    public record FeedbackResponse(Long id) {
    }

    public record FeedbackStatusResponse(boolean submitted) {
    }

    /** 공개 — 비회원도 보낸다. 게이트웨이가 유효한 토큰을 봤으면 회원 id 가 붙는다. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FeedbackResponse submit(@Valid @RequestBody FeedbackRequest request,
                                   @AuthenticationPrincipal AuthenticatedUser user) {
        Long userId = user == null ? null : user.userId();
        return new FeedbackResponse(feedbackService.submit(
                userId, request.source(), request.message(), request.skinReportId(), request.guestAnalysisId()));
    }

    /** 로그인 필요 — 이 리포트에 이미 피드백했는지. 비회원은 서버가 구분할 수 없어 화면이 로컬 기록으로 판단한다. */
    @GetMapping("/status")
    public FeedbackStatusResponse status(@RequestParam("skinReportId") Long skinReportId,
                                         @AuthenticationPrincipal AuthenticatedUser user) {
        return new FeedbackStatusResponse(feedbackService.hasSubmitted(user.userId(), skinReportId));
    }
}
