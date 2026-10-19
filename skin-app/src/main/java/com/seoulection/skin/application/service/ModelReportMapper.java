package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.skin.domain.enums.ModelGrade;
import com.seoulection.skin.domain.enums.SkinCategory;
import com.seoulection.skin.domain.vo.CategoryScore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.stream.DoubleStream;

/**
 * 모델 완료 이벤트({@code skin.analysis.completed.v1}, 계약 0.5.0)의 부위별 등급 → 표준 지표 점수.
 *
 * <p>모델은 모공·주름·색소 세 지표만 준다(수분·유분·거칠기·민감·블랙헤드·여드름·붉은기·피부 타입은 없다 — 설문이 채운다).
 * <ul>
 *   <li>{@code pores_score} ← 볼 {@code poreGrade}</li>
 *   <li>{@code wrinkle_score} ← 이마·미간·눈가 {@code wrinkleGrade} 의 평균</li>
 *   <li>{@code melanin_score} ← 이마·볼 {@code pigmentGrade} 의 평균</li>
 * </ul>
 * 등급은 {@link ModelGrade} 로 0~1 건강도로 편다. 모르는 등급 문자열은 그 부위를 빼고 평균한다(경고 로그).
 * 모델이 주는 {@code totalScore}·{@code regionScores}·{@code skinAge} 는 표준 지표가 아니라 여기서 쓰지 않는다 —
 * Mongo 원문에 그대로 남는다.
 *
 * <p>세 지표가 하나도 안 나오면 예외 — 계약은 지켰는데 값이 전부 해석 불가라면 워커 쪽 변경이라 조용히 넘기면 안 된다.
 */
@Slf4j
@Component
public class ModelReportMapper {

    public List<CategoryScore> toCategories(AnalysisCompletedV1 event) {
        var metrics = event.metrics();
        if (metrics == null) {
            throw new IllegalStateException("성공한 완료 이벤트에 metrics 가 없다: requestId=" + event.requestId());
        }
        List<CategoryScore> categories = new ArrayList<>();

        OptionalDouble pores = average(event.requestId(), ModelGrade.PORE,
                metrics.cheeks() == null ? null : metrics.cheeks().poreGrade());
        pores.ifPresent(score -> categories.add(new CategoryScore(SkinCategory.PORES_SCORE.key(), score)));

        OptionalDouble wrinkle = average(event.requestId(), ModelGrade.WRINKLE,
                metrics.forehead() == null ? null : metrics.forehead().wrinkleGrade(),
                metrics.glabella() == null ? null : metrics.glabella().wrinkleGrade(),
                metrics.eyes() == null ? null : metrics.eyes().wrinkleGrade());
        wrinkle.ifPresent(score -> categories.add(new CategoryScore(SkinCategory.WRINKLE_SCORE.key(), score)));

        OptionalDouble pigment = average(event.requestId(), ModelGrade.PIGMENT,
                metrics.forehead() == null ? null : metrics.forehead().pigmentGrade(),
                metrics.cheeks() == null ? null : metrics.cheeks().pigmentGrade());
        pigment.ifPresent(score -> categories.add(new CategoryScore(SkinCategory.MELANIN_SCORE.key(), score)));

        if (categories.isEmpty()) {
            throw new IllegalStateException("완료 이벤트의 등급을 하나도 해석하지 못했다: requestId=" + event.requestId());
        }
        return List.copyOf(categories);
    }

    /** 해석 가능한 등급들의 건강도 평균. 하나도 없으면 빈 값. */
    private OptionalDouble average(String requestId, ModelGrade kind, String... grades) {
        DoubleStream.Builder scores = DoubleStream.builder();
        for (String grade : grades) {
            if (grade == null) {
                continue;
            }
            OptionalDouble score = kind.healthScoreOf(grade);
            if (score.isPresent()) {
                scores.add(score.getAsDouble());
            } else {
                log.warn("모르는 모델 등급은 건너뛴다: requestId={} kind={} grade={}", requestId, kind, grade);
            }
        }
        return scores.build().average();
    }
}
