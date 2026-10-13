package com.seoulection.survey.domain.entity;

/**
 * 설문 <b>선택지 마스터</b> — 순수 도메인 엔티티(영속 기술 무의존). 관리자(seoulection-admin)가 CRUD한다.
 *
 * <p>원래 {@code AvoidanceFlag}/{@code SkinConcern} enum이던 것을 테이블로 내린 결과다. 관리자가 배포 없이
 * 문구·순서·노출 여부를 바꾸려면 선택지가 데이터여야 한다.
 *
 * @param id           대리 PK.
 * @param questionKey  어느 문항에 속하는가. {@code survey_question.question_key}를 가리키는 문자열.
 * @param code         <b>저장·API 계약 키</b>({@code survey_answer.codes} jsonb 배열에 이 문자열이 들어간다).
 *                     생성 후 <b>불변</b> — 바꾸면 이미 저장된 응답이 가리키는 대상이 사라진다.
 * @param label        사용자에게 노출되는 문구. 관리자가 자유롭게 수정한다.
 * @param value        이 선택지의 점수(0~100). 추천 계산에만 쓰이고 <b>사용자에게는 절대 노출하지 않는다</b>
 *                     ({@code SurveyQuestionsResult.Option}에 이 필드가 없는 이유). 카테고리성 선택지
 *                     (회피 항목, 무응답 등)는 점수 개념이 없으므로 {@code null}이다. 언제든 바뀔 수 있는
 *                     값이라 코드 상수가 아니라 이 컬럼(데이터)에 둔다 — 관리자가 배포 없이 조정한다.
 * @param sortOrder    노출·정규화 순서. 옛 "enum 선언 순서"를 대체하는 결정성의 근거다.
 * @param exclusive    단독 선택 항목인가(옛 {@code AvoidanceFlag.NONE} 규칙). 다른 항목과 동시 선택 시 거부된다.
 *                     단일 선택 문항은 모든 선택지를 exclusive로 둬서 "최대 1개 선택"을 강제한다.
 * @param active       노출 여부. <b>삭제는 soft delete</b>({@code active=false})다 — 하드 삭제하면 이미 이 코드를
 *                     담은 응답의 문구를 되찾을 수 없다.
 * @param capsFeatureAt 이 선택지를 고르면 문항이 속한 지표 점수에 거는 상한(0~100). 예: 결절 "예" → 여드름 점수
 *                     최대 25. 염증성 여드름이 적어도 결절이 있으면 "약한 피부"로 처리되지 않게 한다. 없으면 {@code null}.
 * @param referDermatologist 이 선택지를 고르면 결과 화면에 피부과 진료 안내를 띄운다(예: 깊은 덩어리, 부음·발진).
 */
public record SurveyOption(
        Long id,
        String questionKey,
        String code,
        String label,
        Integer value,
        int sortOrder,
        boolean exclusive,
        boolean active,
        Integer capsFeatureAt,
        boolean referDermatologist
) {

    /** 규칙 없는 보통 선택지(옛 호출부 호환). */
    public SurveyOption(Long id, String questionKey, String code, String label, Integer value,
                        int sortOrder, boolean exclusive, boolean active) {
        this(id, questionKey, code, label, value, sortOrder, exclusive, active, null, false);
    }
}
