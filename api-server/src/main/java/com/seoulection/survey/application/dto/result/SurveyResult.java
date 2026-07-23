package com.seoulection.survey.application.dto.result;

import com.seoulection.survey.domain.entity.SurveyResponse;

import java.time.Instant;
import java.util.List;

/**
 * 설문 응답의 유스케이스 <b>결과</b>(application 계층). 컨트롤러가 이걸 그대로 응답으로 내보낸다.
 *
 * <p><b>왜 presentation DTO가 아니라 여기 있나:</b> 서비스가 반환하는 타입이므로 application에 둔다.
 * presentation의 타입을 application이 import하면 의존이 바깥으로 역류한다(spring.md). skin의
 * {@code SkinAnalysisReportResult} 선례와 동일.
 *
 * <p>선택지 <b>코드</b>만 내려보낸다({@code ["PREGNANT"]}) — 문구(label)는 담지 않는다. 담으면 같은 사실이
 * 이 응답과 {@code GET /survey/questions} 두 곳에 실려 어긋날 수 있다. 프론트는 코드로 조인한다.
 * 배열 순서는 선택지 마스터의 노출 순서({@code sortOrder})다.
 *
 * @param avoidances  회피 성분/상태 코드(예: {@code ["PREGNANT","FRAGRANCE_ALLERGY"]})
 * @param concerns    피부 고민 코드(예: {@code ["ACNE","PORES"]})
 * @param submittedAt 제출 시각
 */
public record SurveyResult(
        List<String> avoidances,
        List<String> concerns,
        Instant submittedAt
) {

    public static SurveyResult from(SurveyResponse r) {
        return new SurveyResult(
                List.copyOf(r.avoidances()),
                List.copyOf(r.concerns()),
                r.submittedAt());
    }
}
