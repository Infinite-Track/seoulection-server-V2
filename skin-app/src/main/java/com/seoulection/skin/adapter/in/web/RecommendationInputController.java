package com.seoulection.skin.adapter.in.web;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.skin.application.service.SkinScoreCombiner;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.survey.application.service.SurveyFeatureResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import com.seoulection.skin.domain.vo.CategoryScore;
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
        return memberInput(report, user.userId());
    }

    /**
     * 이 사용자의 <b>최신</b> 피부 리포트 기준 입력 — 카테고리 탭의 "For Your Skin" 정렬이 쓴다(V1 #67).
     * 리포트가 없으면 404 — recommendation-app 이 이를 SKIN_REPORT_NOT_FOUND(400)로 바꿔 클라이언트를 스캔으로 유도한다.
     *
     * <p>⚠️ 경로가 {@code /reports/{id}/...} 와 겹치지 않게 {@code /reports/latest/...} 가 아니라 따로 뒀다 —
     * {@code {id}} 는 Long 이라 "latest" 가 들어오면 400(타입 불일치)이 되어 두 경로의 구분이 매핑 순서에 기댄다.
     */
    @GetMapping("/api/v1/skin/latest-report/recommendation-input")
    public Map<String, Object> latestInput(@AuthenticationPrincipal AuthenticatedUser user) {
        var report = reports.findLatestByUserId(user.userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return memberInput(report, user.userId());
    }

    private Map<String, Object> memberInput(com.seoulection.skin.domain.entity.SkinReport report, Long userId) {
        var survey = surveys.resolve(userId);
        // 피부 타입은 null 일 수 있다(V14 이후 자체 모델 리포트). Map.of 는 null 값에서 NPE → 추천 전체가 503 이 된다.
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("skin_report_id", report.id());
        body.put("skin_type_code", report.skinTypeCode());
        body.put("categories", combiner.combine(report.categories(), survey));
        // 추천 앱은 recommendation_categories(경계에 맞춰 편 점수)로 순위를 매기고, categories(원점수·등급)는 화면에 그대로 돌려준다.
        body.put("recommendation_categories", combiner.combineForRecommendation(report.categories(), survey));
        body.put("avoidances", survey.avoidances());
        // 성분 선호(V1 #70). 그룹 코드는 product 쪽 AvoidIngredientGroup 과 같은 값이고 NONE 처럼 그룹이 아닌 코드도
        // 섞여 있을 수 있다 — 이름으로 펼치는 것은 product-catalog 의 몫이다(그룹 → 성분 이름의 유일한 출처).
        body.put("avoid_ingredient_groups", survey.avoidIngredientGroups());
        body.put("avoid_ingredient_names", survey.avoidIngredientNames());
        return body;
    }

    /** 비회원 추천 상세가 다시 보낸 원점수. photo_category_keys 는 그중 사진 분석에서 온 지표(웹 비회원 사진 흐름만). */
    public record ScoresInput(java.util.List<CategoryScore> categories,
                              @com.fasterxml.jackson.annotation.JsonProperty("photo_category_keys") java.util.List<String> photoCategoryKeys) {}

    /**
     * 원점수 → 추천용 점수(등급 경계에 맞춰 편 값). 추천 앱의 비회원 상세가 "왜 맞는지" 필요도를 회원과 같은 기준으로
     * 계산하려고 부른다 — 경계는 skin-db(skin_score_policy)에만 있다.
     */
    @PostMapping("/internal/v1/recommendation-scores")
    public Map<String, Object> recommendationScores(@RequestBody ScoresInput input) {
        if (input.categories() == null || input.categories().size() > 30
                || (input.photoCategoryKeys() != null && input.photoCategoryKeys().size() > 30))
            throw new IllegalArgumentException("Invalid scores input.");
        var photoKeys = input.photoCategoryKeys() == null ? java.util.Set.<String>of() : java.util.Set.copyOf(input.photoCategoryKeys());
        return Map.of("categories", combiner.calibrateForRecommendation(input.categories(), photoKeys));
    }

    public record GuestInput(java.util.List<String> avoidances,
        java.util.List<com.seoulection.survey.application.dto.command.SubmitSurveyCommand.AnswerInput> answers) {}

    @PostMapping("/internal/v1/survey/recommendation-input")
    // 서비스 키(X-Service-Key)는 SecurityConfig 의 ServiceKeyFilter 가 /internal/** 전체에 대해 검사한다.
    public Map<String,Object> guest(@RequestBody GuestInput input) {
        if (input.answers()==null || input.avoidances()==null || input.answers().size()>100 || input.avoidances().size()>50)
            throw new IllegalArgumentException("Invalid survey input.");
        var survey = surveys.resolveFromSubmission(input.avoidances(),input.answers());
        // 피부 타입은 null 일 수 있다(SKIN_TYPE_CHECK 미응답·NOT_SURE, 계산 불가 조합). Map.of 는 null 값에서 NPE.
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("skin_type_code", survey.skinTypeCode());
        // COMPUTED(T존·볼·건조감으로 계산) / SELF_DECLARED(자기 선언) / null. 결과 화면이 설명 문구를 가른다(V1 #84).
        body.put("skin_type_source", survey.skinTypeSource() == null ? null : survey.skinTypeSource().name());
        body.put("categories", survey.categoryScores());
        // 추천 앱은 recommendation_categories(경계에 맞춰 편 점수)로 순위를 매기고, categories(원점수·등급)는 화면에 그대로 돌려준다.
        body.put("recommendation_categories", combiner.combineForRecommendation(java.util.List.of(), survey));
        body.put("avoidances", survey.avoidances());
        body.put("avoid_ingredient_groups", survey.avoidIngredientGroups());
        body.put("avoid_ingredient_names", survey.avoidIngredientNames());
        return body;
    }
}
