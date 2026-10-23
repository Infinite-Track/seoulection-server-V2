package com.seoulection.skin.application.service;

import com.seoulection.skin.application.port.out.SkinScorePolicyRepository;
import com.seoulection.skin.domain.entity.SkinScorePolicy;
import com.seoulection.skin.domain.entity.SkinScorePolicy.Source;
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

/**
 * 사진 지표와 설문 지표를 화면·추천용 최종 지표로 합친다. 지표마다 원천이 고정돼 있다:
 * <ul>
 *   <li>CORE(수분·유분·거칠기·민감) — <b>설문만</b>. 설문 답이 없으면 그 지표는 결과에서 <b>뺀다</b>(사진 값으로 대신하지 않는다).
 *       사진 분석기가 주는 값은 분석기마다 있기도 없기도 해서(자체 모델은 안 준다), 분석기에 따라 결과가 달라지지 않게.</li>
 *   <li>그 밖의 지표 — 사진. 사진 분석기가 안 준 지표(자체 모델의 블랙헤드·여드름·붉은기 등)는 설문값이 있으면 그걸로 채운다.</li>
 * </ul>
 * 추천 서버는 없는 지표를 "고민 없음"으로 보고 건너뛰므로, 지표가 빠져도 추천은 된다.
 *
 * <p>Good/Okay/Bad 경계는 <b>점수의 원천에 따라</b> 고른다(V19): 설문 점수는 설문 경계(25/75), 사진 점수는 사진 경계
 * (분포의 P30/P70). 설문 경계가 비어 있으면 사진 경계로 떨어진다.
 */
@Service
@RequiredArgsConstructor
public class SkinScoreCombiner {
    static final Set<String> CORE_SURVEY_FEATURES = Set.of(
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
            CategoryScore selected;
            Source source;
            if (CORE_SURVEY_FEATURES.contains(photo.key())) {
                if (survey == null) {
                    continue; // 설문 없는 CORE 는 뺀다 — 사진 값으로 대신하지 않는다
                }
                selected = survey;
                source = Source.SURVEY;
            } else {
                selected = photo;
                source = Source.PHOTO;
            }
            result.put(photo.key(), classified(selected, policies.get(photo.key()), source));
        }

        // 사진 분석기가 주지 않는 항목은 설문값만으로라도 결과에 포함한다 — 설문 경계로 판정.
        new ArrayList<>(surveyByKey.values())
                .forEach(score -> result.put(score.key(), classified(score, policies.get(score.key()), Source.SURVEY)));
        return List.copyOf(result.values());
    }

    /** 정책(분포 경계)이 있으면 원천에 맞는 경계로 good/okay/bad 를 매긴다. 정책 행이 없는 지표는 판정 없이 그대로. */
    private CategoryScore classified(CategoryScore score, SkinScorePolicy policy, Source source) {
        if (policy == null) {
            return score;
        }
        double value = score.score();
        double lower = policy.badBoundaryFor(source);
        double upper = policy.goodBoundaryFor(source);
        String level = value <= lower ? "bad" : value >= upper ? "good" : "okay";
        return new CategoryScore(score.key(), value, level);
    }
}
