package com.seoulection.feedback.domain.entity;

/** 피드백을 남긴 화면 — 어떤 추천에 대한 의견인가. */
public enum FeedbackSource {
    /** 비회원, 사진만으로 받은 첫 추천 */
    PHOTO_RECOMMENDATION,
    /** 비회원, 설문으로 정교화한 추천 */
    REFINED_RECOMMENDATION,
    /** 회원 추천 */
    MEMBER_RECOMMENDATION
}
