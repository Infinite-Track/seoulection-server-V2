package com.seoulection.survey.domain.entity;

/**
 * 설문 <b>문항 마스터</b> — 순수 도메인 엔티티. 관리자는 {@code title}·{@code active}를 수정한다.
 *
 * <p>{@code questionKey}는 문자열 식별자다. 예전엔 {@code SurveyQuestionKey} enum이었지만, 제출 요청 본문이
 * 문항마다 고정 필드({@code avoidances}, {@code concerns})를 갖는 구조를 벗어나 문항 목록 형태
 * ({@code answers: [{questionKey, codes}]})로 바뀌면서 문항 집합을 코드에 고정할 이유가 사라졌다.
 * 지금은 {@link SurveyOption}과 마찬가지로 행의 추가·삭제가 데이터만으로 가능하다.
 *
 * @param questionKey 자연 PK. {@code survey_question.question_key} 컬럼 값.
 * @param title       화면에 노출되는 질문 문구. 관리자가 수정한다.
 * @param sortOrder   문항 노출 순서.
 * @param active      노출 여부. {@link SurveyOption#active()}와 같은 이유로 <b>삭제는 soft delete</b>다 —
 *                     이미 이 문항으로 답한 {@code survey_answer} 행이 있어, 하드 삭제하면 그 응답이 가리키는
 *                     문항 문구를 되찾을 수 없다. {@code false}면 {@code GET /survey/questions}에서 빠진다.
 * @param tier        {@link SurveyQuestionTier#CORE}(모두에게 노출) 또는
 *                     {@link SurveyQuestionTier#PHOTO_SUBSTITUTE}(사진 분석이 없을 때만 필요). 프론트가
 *                     "사진+설문" vs "설문만" 화면에서 어느 문항을 보여줄지 이 값으로 나눈다 — 문항 키를
 *                     프론트에 하드코딩하지 않기 위함이다({@link SurveyOption}의 {@code exclusive}와 같은 이유).
 */
public record SurveyQuestion(
        String questionKey,
        String title,
        int sortOrder,
        boolean active,
        SurveyQuestionTier tier
) {
}
