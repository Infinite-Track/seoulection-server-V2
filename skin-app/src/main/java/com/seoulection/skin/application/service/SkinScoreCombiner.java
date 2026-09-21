package com.seoulection.skin.application.service;

import com.seoulection.skin.domain.entity.SkinScorePolicy;
import com.seoulection.skin.application.port.out.SkinScorePolicyRepository;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** CORE는 설문, 사진 분석 지표는 사진을 단일 원천으로 삼아 화면·추천에 공통으로 제공한다. */
@Service
@RequiredArgsConstructor
public class SkinScoreCombiner {
    private static final Set<String> CORE_SURVEY_FEATURES = Set.of(
            "water_score", "oily_intensity_score", "rough_score", "sensitivity_score"
    );

    private final SkinScorePolicyRepository policyRepository;

    public List<CategoryScore> combine(List<CategoryScore> photoScores, SurveyDerivedInput surveyInput) {
        Map<String, SkinScorePolicy> policies = policyRepository.findAll().stream()
                .collect(Collectors.toMap(SkinScorePolicy::featureKey, Function.identity()));
        Map<String, CategoryScore> surveyByKey = surveyInput.categoryScores().stream()
                .collect(Collectors.toMap(CategoryScore::key, Function.identity()));
        Map<String, CategoryScore> result = new LinkedHashMap<>();

        for (CategoryScore photo : photoScores) {
            CategoryScore survey = surveyByKey.remove(photo.key());
            SkinScorePolicy policy = policies.get(photo.key());
            if (policy == null) {
                result.put(photo.key(), photo);
                continue;
            }

            // 원천은 관리값과 무관하게 고정한다. CORE 설문이 누락된 예외 상황만 사진값으로 대체한다.
            CategoryScore selected = survey != null && CORE_SURVEY_FEATURES.contains(photo.key())
                    ? survey : photo;
            result.put(photo.key(), classified(photo.key(), selected.label(), selected.score(),
                    policy.badBoundary(), policy.goodBoundary()));
        }

        // 사진 분석기가 주지 않는 항목은 설문값만으로라도 결과에 포함한다.
        new ArrayList<>(surveyByKey.values()).forEach(score -> {
            SkinScorePolicy policy = policies.get(score.key());
            result.put(score.key(), policy == null ? score : classified(score.key(), score.label(), score.score(),
                    policy.badBoundary(), policy.goodBoundary()));
        });

        // 설문 답이 없는 항목은 사진 분포의 P30/P70으로 판정한다.
        result.replaceAll((key, score) -> {
            if (score.level() != null) return score;
            SkinScorePolicy policy = policies.get(key);
            return policy == null ? score : classified(key, score.label(), score.score(),
                    policy.badBoundary(), policy.goodBoundary());
        });
        return List.copyOf(result.values());
    }

    private CategoryScore classified(String key, String label, double score,
                                     double lowerBoundary, double upperBoundary) {
        String level = score <= lowerBoundary ? "bad" : score >= upperBoundary ? "good" : "okay";
        return new CategoryScore(key, label, score, level);
    }
}
