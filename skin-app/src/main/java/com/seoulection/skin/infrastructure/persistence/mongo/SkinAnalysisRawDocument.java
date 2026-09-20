package com.seoulection.skin.infrastructure.persistence.mongo;

import com.seoulection.skin.domain.entity.SkinAnalysisRaw;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * 원본 응답(Mongo)의 <b>영속성 문서</b>. 순수 도메인 {@link SkinAnalysisRaw}과 분리해
 * {@code @Document}/{@code @Id} 매핑을 이 클래스에 가둔다.
 *
 * <p>클래스 애너테이션 {@code @Document}(spring-data)와 필드 타입 {@code org.bson.Document}는
 * 이름이 겹치므로 필드 타입만 풀패키지로 적는다(헷갈림 방지).
 */
@Document("skin_analysis_raw")
public record SkinAnalysisRawDocument(
        @Id String id,
        String provider,
        Instant analyzedAt,
        org.bson.Document rawResponse
) {

    static SkinAnalysisRawDocument fromDomain(SkinAnalysisRaw r) {
        return new SkinAnalysisRawDocument(r.id(), r.provider(), r.analyzedAt(), r.rawResponse());
    }

    SkinAnalysisRaw toDomain() {
        return new SkinAnalysisRaw(id, provider, analyzedAt, rawResponse);
    }
}
