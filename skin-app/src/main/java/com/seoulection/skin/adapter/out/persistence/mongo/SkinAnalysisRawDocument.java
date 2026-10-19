package com.seoulection.skin.adapter.out.persistence.mongo;

import com.seoulection.skin.domain.entity.SkinAnalysisRaw;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/**
 * 원본 응답(Mongo)의 <b>영속성 문서</b>. 순수 도메인 {@link SkinAnalysisRaw}과 분리해
 * {@code @Document}/{@code @Id} 매핑을 이 클래스에 가둔다.
 *
 * <p>클래스 애너테이션 {@code @Document}(spring-data)와 필드 타입 {@code org.bson.Document}는
 * 이름이 겹치므로 필드 타입만 풀패키지로 적는다(헷갈림 방지).
 *
 * <p>{@code poses}·{@code requestId}·{@code modelVersion} 이 없는 옛 문서는 읽으면 {@code null}이 된다 —
 * 도메인의 "기록 전/해당 없음" 의미와 같아 마이그레이션이 필요 없다.
 */
@Document("skin_analysis_raw")
public record SkinAnalysisRawDocument(
        @Id String id,
        String provider,
        String modelVersion,
        String requestId,
        Instant analyzedAt,
        org.bson.Document rawResponse,
        List<String> poses
) {

    static SkinAnalysisRawDocument fromDomain(SkinAnalysisRaw r) {
        return new SkinAnalysisRawDocument(r.id(), r.provider(), r.modelVersion(), r.requestId(),
                r.analyzedAt(), r.rawResponse(), r.poses());
    }

    SkinAnalysisRaw toDomain() {
        return new SkinAnalysisRaw(id, provider, modelVersion, requestId, analyzedAt, rawResponse, poses);
    }
}
