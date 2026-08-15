package com.seoulection.survey.domain.entity;

/**
 * 문항이 언제 필요한지 — {@code questionKey}와 달리 이건 코드에 고정해도 된다. 새 문항이 추가돼도
 * "언제 필요한가"의 종류 자체(모두 vs 사진 대체용)는 잘 안 바뀌고, 계산 로직(추천 계산·프론트 화면 분기)이
 * 이 값에 직접 걸려있어 관리자가 데이터로 자유롭게 늘릴 성격이 아니다.
 */
public enum SurveyQuestionTier {

    /** 항상 노출. AVOIDANCE, 수분/거칠기/유분/민감도 직접·상황형, 피부타입이 여기 속한다. */
    CORE,

    /**
     * 사진 분석이 없을 때만 필요한 모공/블랙헤드/멜라닌/여드름/레드스팟/주름 확장 문항.
     */
    PHOTO_SUBSTITUTE
}
