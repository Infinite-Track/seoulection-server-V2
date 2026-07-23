package com.seoulection.survey.domain.entity;

import com.seoulection.survey.domain.enums.SurveyQuestionKey;

/**
 * 설문 <b>문항 마스터</b> — 순수 도메인 엔티티. 관리자는 {@code title}만 수정한다.
 *
 * <p>행의 <b>추가·삭제는 없다.</b> {@link SurveyQuestionKey} 상수 하나당 한 행이 고정으로 대응하며,
 * 그 이유는 해당 enum 주석에 있다(문항 = 요청 본문 필드).
 *
 * @param questionKey 자연 PK. {@link SurveyQuestionKey} 상수명.
 * @param title       화면에 노출되는 질문 문구. 관리자가 수정한다.
 * @param sortOrder   문항 노출 순서.
 */
public record SurveyQuestion(
        SurveyQuestionKey questionKey,
        String title,
        int sortOrder
) {
}
