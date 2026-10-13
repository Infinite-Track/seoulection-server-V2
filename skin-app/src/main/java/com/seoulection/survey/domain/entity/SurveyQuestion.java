package com.seoulection.survey.domain.entity;

/**
 * 설문 <b>문항 마스터</b> — 순수 도메인 엔티티. 관리자는 {@code title}·{@code active}와
 * 지표 매핑({@code featureKey}·{@code weight}·{@code role})을 수정한다.
 *
 * <p>{@code questionKey}는 문자열 식별자다. 예전엔 {@code SurveyQuestionKey} enum이었지만, 제출 요청 본문이
 * 문항마다 고정 필드({@code avoidances}, {@code concerns})를 갖는 구조를 벗어나 문항 목록 형태
 * ({@code answers: [{questionKey, codes}]})로 바뀌면서 문항 집합을 코드에 고정할 이유가 사라졌다.
 * 지금은 {@link SurveyOption}과 마찬가지로 행의 추가·삭제가 데이터만으로 가능하다.
 *
 * <p>지표 매핑도 같은 이유로 데이터다(V11). 전에는 {@code SurveyFeatureResolver}의 고정 목록이 "어느 문항이
 * 어느 지표에 들어가나"를 정해서, 관리자가 새 문항을 만들어도 추천 계산에는 조용히 빠졌다.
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
 * @param featureKey  이 문항의 답이 들어가는 피부 지표({@code skin_score_policy.feature_key}, 예: {@code water_score}).
 *                     점수가 없는 문항(회피 성분, 피부타입 확인)은 {@code null}.
 * @param weight      같은 지표에 묶인 문항들 사이의 비중(0~100). 합이 100이 아니어도 리졸버가 답한 문항의
 *                     비중 합으로 나눠 정규화한다 — "Not sure"로 빠진 문항이 있어도 나머지로 계산되는 이유다.
 * @param role        {@link SurveyQuestionRole} — 답을 산식에 넣는지(CORE), 보조값으로만 두는지(MODIFIER),
 *                     점수가 아예 없는지(FLAG).
 */
public record SurveyQuestion(
        String questionKey,
        String title,
        int sortOrder,
        boolean active,
        SurveyQuestionTier tier,
        String featureKey,
        int weight,
        SurveyQuestionRole role
) {

    /** 지표 매핑 없이(점수 없는 문항, 또는 옛 호출부) 만든다 — {@code role}은 FLAG, {@code weight}는 100. */
    public SurveyQuestion(String questionKey, String title, int sortOrder, boolean active, SurveyQuestionTier tier) {
        this(questionKey, title, sortOrder, active, tier, null, 100, SurveyQuestionRole.FLAG);
    }

    /** 점수 산식에 들어가는 문항인가 — CORE 역할이고 지표가 지정돼 있어야 한다. */
    public boolean scoresFeature() {
        return role == SurveyQuestionRole.SCORE && featureKey != null;
    }
}
