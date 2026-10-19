package com.seoulection.skin.adapter.out.persistence.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;

/**
 * Spring Data Mongo 리포지토리(영속성 문서 전용, 내부용).
 * 도메인 포트 {@code SkinAnalysisRawRepository}는 {@link SkinAnalysisRawRepositoryImpl}이 감싸 구현한다.
 */
interface SkinAnalysisRawMongoRepository extends MongoRepository<SkinAnalysisRawDocument, String> {

    /** 요청 id 로 묶인 원문(그림자 호출 등 리포트가 가리키지 않는 것 포함)을 지운다. */
    long deleteByRequestIdIn(Collection<String> requestIds);
}
