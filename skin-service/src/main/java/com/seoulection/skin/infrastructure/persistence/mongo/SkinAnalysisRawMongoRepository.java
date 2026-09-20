package com.seoulection.skin.infrastructure.persistence.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * Spring Data Mongo 리포지토리(영속성 문서 전용, 내부용).
 * 도메인 포트 {@code SkinAnalysisRawRepository}는 {@link SkinAnalysisRawRepositoryImpl}이 감싸 구현한다.
 */
interface SkinAnalysisRawMongoRepository extends MongoRepository<SkinAnalysisRawDocument, String> {
}
