package com.seoulection.skin.adapter.out.persistence.mongo;

import com.seoulection.skin.domain.entity.SkinAnalysisRaw;
import com.seoulection.skin.application.port.out.SkinAnalysisRawRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;

/**
 * 원본 응답 저장소 포트({@link SkinAnalysisRawRepository})의 Mongo <b>어댑터</b>.
 * Spring Data Mongo 리포지토리에 위임하고, 경계에서 도메인↔영속 문서를 변환한다.
 */
@Repository
@RequiredArgsConstructor
public class SkinAnalysisRawRepositoryImpl implements SkinAnalysisRawRepository {

    private final SkinAnalysisRawMongoRepository mongoRepository;

    @Override
    public SkinAnalysisRaw save(SkinAnalysisRaw raw) {
        return mongoRepository.save(SkinAnalysisRawDocument.fromDomain(raw)).toDomain();
    }

    @Override
    public Optional<SkinAnalysisRaw> findById(String id) {
        return mongoRepository.findById(id).map(SkinAnalysisRawDocument::toDomain);
    }

    @Override
    public void deleteAllById(Collection<String> ids) {
        mongoRepository.deleteAllById(ids);
    }

    @Override
    public void deleteAllByRequestId(Collection<String> requestIds) {
        if (requestIds.isEmpty()) {
            return;
        }
        mongoRepository.deleteByRequestIdIn(requestIds);
    }
}
