package com.seoulection.survey.application.dto.result;

import com.seoulection.survey.domain.entity.SurveyAnswer;

import java.time.Instant;
import java.util.Comparator;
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
 * <p>{@code avoidances}는 전용 필드로 남기고(회피 문항은 이 변경과 무관), 그 외 문항(Q1~Q7 등)은
 * {@code answers}에 문항 키·코드 쌍으로 담는다.
 *
 * @param avoidances  회피 성분/상태 코드(예: {@code ["PREGNANT","FRAGRANCE_ALLERGY"]})
 * @param answers     그 외 문항의 답. 문항 노출 순서({@code SurveyQuestion.sortOrder})로 정렬된다.
 * @param submittedAt 가장 최근에 답한 시각(문항별로 upsert되므로 답들 중 최댓값)
 */
public record SurveyResult(
        List<String> avoidances,
        List<AnswerResult> answers,
        Instant submittedAt
) {

    /**
     * @param questionKey 문항 식별자
     * @param codes       선택한 옵션 코드. 카탈로그 노출 순서.
     */
    public record AnswerResult(String questionKey, List<String> codes) {

        static AnswerResult from(SurveyAnswer answer) {
            return new AnswerResult(answer.questionKey(), List.copyOf(answer.codes()));
        }
    }

    /**
     * @param avoidanceQuestionKey AVOIDANCE 문항의 키. 이 값과 일치하는 답만 {@code avoidances}로 빠지고
     *                             나머지는 {@code answers}에 남는다.
     * @param answers              문항 노출 순서로 이미 정렬된 답 목록(호출자가 정렬 책임을 진다 — 이 팩토리는
     *                             정렬하지 않는다).
     */
    public static SurveyResult from(String avoidanceQuestionKey, List<SurveyAnswer> answers) {
        List<String> avoidances = answers.stream()
                .filter(a -> a.questionKey().equals(avoidanceQuestionKey))
                .findFirst()
                .map(a -> List.copyOf(a.codes()))
                .orElseGet(List::of);

        List<AnswerResult> rest = answers.stream()
                .filter(a -> !a.questionKey().equals(avoidanceQuestionKey))
                .map(AnswerResult::from)
                .toList();

        Instant submittedAt = answers.stream()
                .map(SurveyAnswer::answeredAt)
                .max(Comparator.naturalOrder())
                .orElse(null);

        return new SurveyResult(avoidances, rest, submittedAt);
    }
}
