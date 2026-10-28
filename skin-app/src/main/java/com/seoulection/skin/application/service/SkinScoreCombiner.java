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

    /** 추천용으로 편 점수의 Bad 구간 위끝과 Good 구간 아래끝. 필요도로는 0.7 이상이 Bad, 0.3 이하가 Good 이다. */
    static final double CALIBRATED_BAD_TOP = 0.3;
    static final double CALIBRATED_GOOD_BOTTOM = 0.7;

    private final SkinScorePolicyRepository policyRepository;

    /** 화면·리포트용 — 원점수에 원천별 경계로 Good/Okay/Bad 를 붙인다. */
    public List<CategoryScore> combine(List<CategoryScore> photoScores, SurveyDerivedInput surveyInput) {
        return resolve(photoScores, surveyInput).stream()
                .map(r -> classified(r.score(), r.policy(), r.source()))
                .toList();
    }

    /**
     * 추천 계산용 — {@link #combine}과 같은 원천·경계로 판정하되, 점수를 그 경계에 맞춰 다시 편다(V1 #90 과 같다):
     * Bad 구간(경계 이하)은 0~0.3, Okay 는 0.3~0.7, Good(경계 이상)은 0.7~1.
     *
     * <p>추천 앱은 "필요도 = 1 − 점수"로 순위를 매기는데, 사진 경계는 사람들 점수 분포의 P30/P70 이라 지표마다
     * 높이가 다르다(예: 색소 Bad 0.80 이하). 원점수를 그대로 넘기면 화면에서 Bad 인 색소(0.78)의 필요도가 0.22 에
     * 그쳐, Bad 인데도 추천에 거의 반영되지 않았다. 다시 펴면 어느 지표든 Bad 면 필요도 0.7 이상이 된다.
     * 화면에 보여 주는 점수는 바꾸지 않는다 — recommendation-input 의 recommendation_categories 로만 나간다.
     */
    public List<CategoryScore> combineForRecommendation(List<CategoryScore> photoScores, SurveyDerivedInput surveyInput) {
        return resolve(photoScores, surveyInput).stream()
                .map(r -> {
                    CategoryScore classified = classified(r.score(), r.policy(), r.source());
                    if (r.policy() == null) {
                        return classified;
                    }
                    double calibrated = calibrated(r.score().score(),
                            r.policy().badBoundaryFor(r.source()), r.policy().goodBoundaryFor(r.source()));
                    return new CategoryScore(classified.key(), calibrated, classified.level());
                })
                .toList();
    }

    /**
     * 이미 합쳐진 점수(원점수)를 추천용으로 편다 — 비회원 추천 상세처럼 클라이언트가 원점수를 다시 보내는 경로용(V1 #90).
     * 지표의 원천은 {@code photoKeys}에 있으면 사진, 아니면 설문으로 본다(비회원은 사진 흐름의 사진 지표만 사진이다).
     */
    public List<CategoryScore> calibrateForRecommendation(List<CategoryScore> scores, Set<String> photoKeys) {
        Map<String, SkinScorePolicy> policies = policyRepository.findAll().stream()
                .collect(Collectors.toMap(SkinScorePolicy::featureKey, Function.identity()));
        return scores.stream()
                .map(score -> {
                    SkinScorePolicy policy = policies.get(score.key());
                    Source source = photoKeys.contains(score.key()) ? Source.PHOTO : Source.SURVEY;
                    CategoryScore classified = classified(score, policy, source);
                    if (policy == null) {
                        return classified;
                    }
                    double calibrated = calibrated(score.score(), policy.badBoundaryFor(source), policy.goodBoundaryFor(source));
                    return new CategoryScore(classified.key(), calibrated, classified.level());
                })
                .toList();
    }

    /**
     * 경계 기준 구간별 선형 변환. 경계가 비정상(good ≤ bad)이면 원점수를 그대로 둔다 — 어드민 값을 잘못 넣어도 추천이
     * 멈추지 않게.
     */
    static double calibrated(double score, double bad, double good) {
        double value = Math.max(0.0, Math.min(1.0, score));
        if (good <= bad) {
            return value;
        }
        if (value <= bad) {
            return bad <= 0 ? 0.0 : CALIBRATED_BAD_TOP * value / bad;
        }
        if (value < good) {
            return CALIBRATED_BAD_TOP + (CALIBRATED_GOOD_BOTTOM - CALIBRATED_BAD_TOP) * (value - bad) / (good - bad);
        }
        return good >= 1 ? 1.0 : CALIBRATED_GOOD_BOTTOM + (1 - CALIBRATED_GOOD_BOTTOM) * (value - good) / (1 - good);
    }

    /** 지표마다 쓸 점수·정책·원천을 고른다. 정책 행이 없는 지표는 policy 가 null 이다. */
    private List<Resolved> resolve(List<CategoryScore> photoScores, SurveyDerivedInput surveyInput) {
        Map<String, SkinScorePolicy> policies = policyRepository.findAll().stream()
                .collect(Collectors.toMap(SkinScorePolicy::featureKey, Function.identity()));
        Map<String, CategoryScore> surveyByKey = surveyInput.categoryScores().stream()
                .collect(Collectors.toMap(CategoryScore::key, Function.identity()));
        Map<String, Resolved> result = new LinkedHashMap<>();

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
            result.put(photo.key(), new Resolved(selected, policies.get(photo.key()), source));
        }

        // 사진 분석기가 주지 않는 항목은 설문값만으로라도 결과에 포함한다 — 설문 경계로 판정.
        new ArrayList<>(surveyByKey.values())
                .forEach(score -> result.put(score.key(), new Resolved(score, policies.get(score.key()), Source.SURVEY)));
        return List.copyOf(result.values());
    }

    private record Resolved(CategoryScore score, SkinScorePolicy policy, Source source) {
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
