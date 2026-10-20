package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.contract.skin.AnalysisCompletedV1.AnalysisCompletedV1MetricsValue;
import com.seoulection.skin.domain.enums.ModelGrade;
import com.seoulection.skin.domain.enums.SkinCategory;
import com.seoulection.skin.domain.vo.CategoryScore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.function.Function;

/**
 * 모델 완료 이벤트({@code skin.analysis.completed.v1}, 계약 0.7.0)의 <b>부위별 등급</b>({@code metrics}) → 표준 지표 점수.
 *
 * <p>모델은 모공·주름·색소 세 지표만 준다(수분·유분·거칠기·민감·블랙헤드·여드름·붉은기·피부 타입은 없다 — 설문이 채운다).
 * <ul>
 *   <li>{@code pores_score} ← 부위들의 {@code poreGrade}</li>
 *   <li>{@code wrinkle_score} ← 부위들의 {@code wrinkleGrade}</li>
 *   <li>{@code melanin_score} ← 부위들의 {@code pigmentGrade}</li>
 * </ul>
 * 부위마다 등급을 {@link ModelGrade} 로 0~1 건강도로 펴고, 그 지표를 예측한 부위들의 <b>평균</b>을 쓴다. 모르는 등급 문자열은 그 부위만
 * 뺀다(경고 로그). 워커의 0~100 점수({@code totalScore}·{@code regionScores})·모공 개수·주름 Ra·피부 나이는 표준 지표가 아니라
 * 여기서 쓰지 않는다 — Mongo 원문에 그대로 남는다.
 *
 * <p>세 지표가 하나도 안 나오면 예외 — 계약은 지켰는데 값이 전부 해석 불가라면 워커 쪽 변경이라 조용히 넘기면 안 된다.
 *
 * <p>만드는 지표는 {@code PhotoAnalysisProvider.MODEL} 의 신뢰 지표와 같아야 한다(테스트가 묶는다). 비회원 동기 HTTP 경로
 * ({@code ModelHttpSkinAnalyzer})도 같은 변환을 쓴다.
 */
@Slf4j
@Component
public class ModelReportMapper {

    /** 모델의 등급 한 개 — 등급 문자열과 기대 등급(연속값). 둘 다 없을 수 있다. */
    public record Grade(String grade, Double expected) {
    }

    /** 비동기 경로: 완료 이벤트(계약 0.7.0)의 부위별 {@code metrics}. */
    public List<CategoryScore> toCategories(AnalysisCompletedV1 event) {
        var metrics = event.metrics();
        if (metrics == null) {
            throw new IllegalStateException("성공한 완료 이벤트에 metrics 가 없다: requestId=" + event.requestId());
        }
        // 크롭을 못 얻은 부위는 값이 null 로 온다.
        List<AnalysisCompletedV1MetricsValue> regions = metrics.values().stream().filter(Objects::nonNull).toList();
        List<CategoryScore> categories = new ArrayList<>();

        average(event.requestId(), ModelGrade.PORE, regions, AnalysisCompletedV1MetricsValue::poreGrade)
                .ifPresent(s -> categories.add(new CategoryScore(SkinCategory.PORES_SCORE.key(), s)));
        average(event.requestId(), ModelGrade.WRINKLE, regions, AnalysisCompletedV1MetricsValue::wrinkleGrade)
                .ifPresent(s -> categories.add(new CategoryScore(SkinCategory.WRINKLE_SCORE.key(), s)));
        average(event.requestId(), ModelGrade.PIGMENT, regions, AnalysisCompletedV1MetricsValue::pigmentGrade)
                .ifPresent(s -> categories.add(new CategoryScore(SkinCategory.MELANIN_SCORE.key(), s)));

        if (categories.isEmpty()) {
            throw new IllegalStateException("완료 이벤트의 등급을 하나도 해석하지 못했다: requestId=" + event.requestId());
        }
        return List.copyOf(categories);
    }

    /**
     * 등급 세 개 → 표준 지표. 비동기(완료 이벤트)와 동기(비회원 HTTP) 경로가 같은 규칙을 쓴다.
     *
     * @param reference 로그용 식별자(요청 id 등)
     */
    public List<CategoryScore> toCategories(String reference, Grade pore, Grade wrinkle, Grade pigment) {
        List<CategoryScore> categories = new ArrayList<>();
        score(reference, ModelGrade.PORE, pore)
                .ifPresent(s -> categories.add(new CategoryScore(SkinCategory.PORES_SCORE.key(), s)));
        score(reference, ModelGrade.WRINKLE, wrinkle)
                .ifPresent(s -> categories.add(new CategoryScore(SkinCategory.WRINKLE_SCORE.key(), s)));
        score(reference, ModelGrade.PIGMENT, pigment)
                .ifPresent(s -> categories.add(new CategoryScore(SkinCategory.MELANIN_SCORE.key(), s)));
        if (categories.isEmpty()) {
            throw new IllegalStateException("모델 등급을 하나도 해석하지 못했다: " + reference);
        }
        return List.copyOf(categories);
    }

    /** 그 등급을 가진 부위들의 건강도 평균. 해석할 수 있는 부위가 없으면 빈 값. */
    private OptionalDouble average(String requestId, ModelGrade kind, List<AnalysisCompletedV1MetricsValue> regions,
                                   Function<AnalysisCompletedV1MetricsValue, String> gradeOf) {
        return regions.stream()
                .map(gradeOf)
                .filter(Objects::nonNull)
                .map(grade -> {
                    OptionalDouble score = kind.healthScoreOf(grade);
                    if (score.isEmpty()) {
                        log.warn("모르는 모델 등급은 건너뛴다: requestId={} kind={} grade={}", requestId, kind, grade);
                    }
                    return score;
                })
                .filter(OptionalDouble::isPresent)
                .mapToDouble(OptionalDouble::getAsDouble)
                .average();
    }

    /** 기대 등급이 있으면 그걸로, 없으면 등급 문자열로. 둘 다 못 쓰면 빈 값. */
    private OptionalDouble score(String reference, ModelGrade kind, Grade value) {
        if (value == null) {
            return OptionalDouble.empty();
        }
        if (value.expected() != null) {
            return OptionalDouble.of(kind.healthScoreOfExpected(value.expected()));
        }
        if (value.grade() == null) {
            return OptionalDouble.empty();
        }
        OptionalDouble fromGrade = kind.healthScoreOf(value.grade());
        if (fromGrade.isEmpty()) {
            log.warn("모르는 모델 등급은 건너뛴다: {} kind={} grade={}", reference, kind, value.grade());
        }
        return fromGrade;
    }
}
