package com.seoulection.skin.presentation;

import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.skin.application.SkinScoreCombiner;
import com.seoulection.skin.domain.repository.SkinReportRepository;
import com.seoulection.survey.application.SurveyFeatureResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class RecommendationInputController {
    private final SkinReportRepository reports;
    private final SurveyFeatureResolver surveys;
    private final SkinScoreCombiner combiner;

    @GetMapping("/api/v1/skin/reports/{id}/recommendation-input")
    public Map<String, Object> input(@PathVariable Long id, @AuthenticationPrincipal AuthenticatedUser user) {
        var report = reports.findById(id).filter(r -> r.userId().equals(user.userId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var survey = surveys.resolve(user.userId());
        return Map.of("skin_type_code", report.skinTypeCode(), "categories", combiner.combine(report.categories(), survey),
                "avoidances", survey.avoidances());
    }

    @org.springframework.beans.factory.annotation.Value("${app.service-api-key:}")
    private String serviceKey;
    public record GuestInput(java.util.List<String> avoidances,
        java.util.List<com.seoulection.survey.application.dto.command.SubmitSurveyCommand.AnswerInput> answers) {}

    @PostMapping("/internal/v1/survey/recommendation-input")
    public Map<String,Object> guest(@RequestBody GuestInput input,
            @RequestHeader(value="X-Service-Key",defaultValue="") String key) {
        if (serviceKey.isBlank() || !java.security.MessageDigest.isEqual(serviceKey.getBytes(java.nio.charset.StandardCharsets.UTF_8), key.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (input.answers()==null || input.avoidances()==null || input.answers().size()>100 || input.avoidances().size()>50)
            throw new IllegalArgumentException("Invalid survey input.");
        var survey = surveys.resolveFromSubmission(input.avoidances(),input.answers());
        return Map.of("skin_type_code",survey.skinTypeCode(),"categories",survey.categoryScores(),"avoidances",survey.avoidances());
    }
}
