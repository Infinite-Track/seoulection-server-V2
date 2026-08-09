package com.seoulection.skin.domain.repository;

import com.seoulection.skin.domain.entity.PhotoQualityPolicy;

/**
 * 사진 품질 정책 조회 <b>포트</b>. {@code SurveyOptionRepository}와 같은 이유로 읽기 전용이다 —
 * 쓰기는 관리자 서버(seoulection-admin)의 몫이다.
 */
public interface PhotoQualityPolicyRepository {

    /** 호출마다 다시 읽는다(캐시 없음) — 어드민이 값을 바꾸면 다음 분석부터 바로 반영돼야 한다. */
    PhotoQualityPolicy find();
}
