package com.seoulection.skin.application.port.out;

import com.seoulection.skin.domain.entity.SkinAnalysisRaw;

import java.util.Optional;

/**
 * 원본 응답 저장소 <b>포트</b>(도메인이 정의하는 계약). Mongo 같은 기술은 여기 없다.
 * 구현(어댑터)은 {@code infrastructure.persistence.mongo.SkinAnalysisRawRepositoryImpl}.
 */
public interface SkinAnalysisRawRepository {

    SkinAnalysisRaw save(SkinAnalysisRaw raw);

    Optional<SkinAnalysisRaw> findById(String id);
}
