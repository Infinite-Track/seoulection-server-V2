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

/**
 * 모델 완료 이벤트({@code skin.analysis.completed.v1}, 계약 0.6.0)의 <b>얼굴 전체 등급</b>({@code totalScore}) → 표준 지표 점수.
 *
 * <p>모델은 모공·주름·색소 세 지표만 준다(수분·유분·거칠기·민감·블랙헤드·여드름·붉은기·피부 타입은 없다 — 설문이 채운다).
 * <ul>
 *   <li>{@code pores_score} ← {@code totalScore.poreGrade}</li>
 *   <li>{@code wrinkle_score} ← {@code totalScore.wrinkleGrade}</li>
 *   <li>{@code melanin_score} ← {@code totalScore.pigmentGrade}</li>
 * </ul>
 * 등급은 {@link ModelGrade} 로 0~1 건강도로 편다. 기대 등급({@code expected}, 연속값)이 있으면 그걸 쓰고, 없으면 등급 문자열로.
 * 모르는 등급 문자열은 그 지표를 뺀다(경고 로그). 부위별 결과({@code regionScores})·모공 개수·주름 Ra·피부 나이는 표준 지표가
 * 아니라 여기서 쓰지 않는다 — Mongo 원문에 그대로 남는다.
 *
 * <p>세 지표가 하나도 안 나오면 예외 — 계약은 지켰는데 값이 전부 해석 불가라면 워커 쪽 변경이라 조용히 넘기면 안 된다.
 */
@Slf4j
@Component
public class ModelReportMapper {

    public List<CategoryScore> toCategories(AnalysisCompletedV1 event) {
        var total = event.totalScore();
        if (total == null) {
            throw new IllegalStateException("성공한 완료 이벤트에 totalScore 가 없다: requestId=" + event.requestId());
        }
        List<CategoryScore> categories = new ArrayList<>();

        OptionalDouble pores = score(event.requestId(), ModelGrade.PORE,
                total.poreGrade() == null ? null : total.poreGrade().grade(),
                total.poreGrade() == null ? null : total.poreGrade().expected());
        pores.ifPresent(s -> categories.add(new CategoryScore(SkinCategory.PORES_SCORE.key(), s)));

        OptionalDouble wrinkle = score(event.requestId(), ModelGrade.WRINKLE,
                total.wrinkleGrade() == null ? null : total.wrinkleGrade().grade(),
                total.wrinkleGrade() == null ? null : total.wrinkleGrade().expected());
        wrinkle.ifPresent(s -> categories.add(new CategoryScore(SkinCategory.WRINKLE_SCORE.key(), s)));

        OptionalDouble pigment = score(event.requestId(), ModelGrade.PIGMENT,
                total.pigmentGrade() == null ? null : total.pigmentGrade().grade(),
                total.pigmentGrade() == null ? null : total.pigmentGrade().expected());
        pigment.ifPresent(s -> categories.add(new CategoryScore(SkinCategory.MELANIN_SCORE.key(), s)));

        if (categories.isEmpty()) {
            throw new IllegalStateException("완료 이벤트의 등급을 하나도 해석하지 못했다: requestId=" + event.requestId());
        }
        return List.copyOf(categories);
    }

    /** 기대 등급이 있으면 그걸로, 없으면 등급 문자열로. 둘 다 못 쓰면 빈 값. */
    private OptionalDouble score(String requestId, ModelGrade kind, String grade, Double expected) {
        if (expected != null) {
            return OptionalDouble.of(kind.healthScoreOfExpected(expected));
        }
        if (grade == null) {
            return OptionalDouble.empty();
        }
        OptionalDouble fromGrade = kind.healthScoreOf(grade);
        if (fromGrade.isEmpty()) {
            log.warn("모르는 모델 등급은 건너뛴다: requestId={} kind={} grade={}", requestId, kind, grade);
        }
        return fromGrade;
    }
}
