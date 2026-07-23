package com.seoulection.survey.domain.enums;

/**
 * 설문 <b>문항 식별자</b>. 선택지와 달리 이건 DB로 내리지 않고 코드에 남긴다.
 *
 * <p><b>왜 여기만 enum인가:</b> 문항 하나가 제출 요청 본문의 필드 하나와 1:1로 대응한다
 * ({@code {"avoidances": [...], "concerns": [...]}}). 문항을 관리자가 추가·삭제할 수 있게 만들려면
 * 요청 본문이 {@code {"answers":[{"questionKey":…,"codes":[…]}]}} 형태로 바뀌어야 하고, 그건 프론트 계약을
 * 통째로 깨뜨린다. 그래서 <b>문항 집합은 고정(코드), 문구와 선택지는 가변(DB)</b>으로 나눴다.
 *
 * <p>상수명은 {@code survey_question.question_key} / {@code survey_option.question_key} 컬럼 값이다 → 변경 금지.
 */
public enum SurveyQuestionKey {

    /** Q1 — 회피 성분/상태. 제출 요청의 {@code avoidances} 필드. */
    AVOIDANCE,

    /** Q2 — 피부 고민. 제출 요청의 {@code concerns} 필드. */
    CONCERN
}
