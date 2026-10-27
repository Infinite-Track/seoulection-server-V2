package com.seoulection.skin.domain.enums;

/**
 * 리포트를 무엇으로 만들었나.
 *
 * <p>{@link #PHOTO}는 사진 분석(사진 지표 + 조회 때 합치는 설문), {@link #SURVEY}는 회원이 사진 없이 설문만으로
 * 받은 리포트다 — 사진 지표·분석기 꼬리표가 비어 있고 합치면 설문 점수만 남는다. 이름은 DB({@code skin_report.source})와
 * 응답 계약이라 바꾸지 않는다.
 */
public enum SkinReportSource {
    PHOTO,
    SURVEY
}
