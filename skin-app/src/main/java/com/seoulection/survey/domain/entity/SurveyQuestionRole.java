package com.seoulection.survey.domain.entity;

/**
 * 문항의 답이 <b>점수에 어떻게 쓰이는가</b>. {@link SurveyQuestionTier}가 "언제 보여주나"라면 이건 "어떻게 계산하나"다.
 *
 * <p>종류 자체는 코드에 고정해도 된다 — 리졸버의 분기가 이 값에 직접 걸려 있어 관리자가 데이터로 늘릴 성격이 아니다.
 * 반면 어느 지표에 몇 %로 들어가는지는 데이터({@code feature_key}, {@code weight})다.
 */
public enum SurveyQuestionRole {
    /** 지표 점수 산식에 들어간다. 같은 지표의 SCORE 문항끼리 {@code weight}로 가중 평균한다. ({@link SurveyQuestionTier#CORE}와 이름이 겹치지 않도록 CORE 가 아니라 SCORE.) */
    SCORE,
    /**
     * 산식에는 넣지 않고 보조값으로만 저장한다. 선택 문항이 여기 속한다 — 답한 사람과 안 한 사람의 점수 정의가
     * 달라지면 사용자 간 점수를 비교할 수 없기 때문이다. 파일럿에서 예측력이 확인되면 SCORE로 올린다.
     */
    MODIFIER,
    /** 점수가 없다. 회피 성분·피부타입 확인·진료 안내 같은 표시·규칙용 문항. */
    FLAG
}
