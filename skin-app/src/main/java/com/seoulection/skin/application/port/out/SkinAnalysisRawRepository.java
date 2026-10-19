package com.seoulection.skin.application.port.out;

import com.seoulection.skin.domain.entity.SkinAnalysisRaw;

import java.util.Collection;
import java.util.Optional;

/**
 * 원본 응답 저장소 <b>포트</b>(도메인이 정의하는 계약). Mongo 같은 기술은 여기 없다.
 * 구현(어댑터)은 {@code infrastructure.persistence.mongo.SkinAnalysisRawRepositoryImpl}.
 */
public interface SkinAnalysisRawRepository {

    SkinAnalysisRaw save(SkinAnalysisRaw raw);

    Optional<SkinAnalysisRaw> findById(String id);

    /** 회원 탈퇴 — 원본 응답을 지운다. 이미 없는 id 는 무시한다(멱등). */
    void deleteAllById(Collection<String> ids);

    /**
     * 회원 탈퇴 — 비동기 요청 id 로 묶인 원본을 지운다. 그림자 호출(AILabTools 비교용)의 원문은 리포트가 가리키지 않아
     * {@link #deleteAllById} 로는 못 찾는다. 멱등.
     */
    void deleteAllByRequestId(Collection<String> requestIds);
}
