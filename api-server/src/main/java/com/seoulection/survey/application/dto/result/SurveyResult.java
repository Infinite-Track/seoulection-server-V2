package com.seoulection.survey.application.dto.result;

import com.seoulection.survey.domain.entity.SurveyResponse;
import com.seoulection.survey.domain.enums.AvoidanceFlag;
import com.seoulection.survey.domain.enums.SkinConcern;

import java.time.Instant;
import java.util.List;

/**
 * 설문 응답의 유스케이스 <b>결과</b>(application 계층). 컨트롤러가 이걸 그대로 응답으로 내보낸다.
 *
 * <p><b>왜 presentation DTO가 아니라 여기 있나:</b> 서비스가 반환하는 타입이므로 application에 둔다.
 * presentation의 타입을 application이 import하면 의존이 바깥으로 역류한다(spring.md). skin의
 * {@code SkinAnalysisReportResult} 선례와 동일.
 *
 * <p>enum은 필드 타입 그대로 두고 Jackson 3가 {@code name()}으로 직렬화한다 → {@code ["PREGNANT"]} 코드 배열.
 * 배열 순서 = 도메인 {@code EnumSet} 정규화 결과(선언 순서).
 *
 * @param avoidances  회피 성분/상태(예: {@code ["PREGNANT","FRAGRANCE_ALLERGY"]})
 * @param concerns    피부 고민(예: {@code ["ACNE","PORES"]})
 * @param submittedAt 제출 시각
 */
public record SurveyResult(
        List<AvoidanceFlag> avoidances,
        List<SkinConcern> concerns,
        Instant submittedAt
) {

    public static SurveyResult from(SurveyResponse r) {
        // EnumSet(선언 순서) → List로 옮겨 결정적 순서를 유지.
        return new SurveyResult(
                List.copyOf(r.avoidances()),
                List.copyOf(r.concerns()),
                r.submittedAt());
    }
}
