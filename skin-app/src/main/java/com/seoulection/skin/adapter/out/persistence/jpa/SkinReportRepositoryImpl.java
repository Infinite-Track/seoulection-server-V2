package com.seoulection.skin.adapter.out.persistence.jpa;

import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 가공 리포트 저장소 포트({@link SkinReportRepository})의 JPA <b>어댑터</b>.
 * Spring Data 리포지토리에 위임하고, 경계에서 도메인↔영속 엔티티를 변환한다.
 */
@Repository
@RequiredArgsConstructor
public class SkinReportRepositoryImpl implements SkinReportRepository {

    private final SkinReportJpaRepository jpaRepository;

    @Override
    public SkinReport save(SkinReport report) {
        return jpaRepository.save(SkinReportJpaEntity.fromDomain(report)).toDomain();
    }

    @Override
    public Optional<SkinReport> findById(Long id) {
        return jpaRepository.findById(id).map(SkinReportJpaEntity::toDomain);
    }

    @Override
    public Optional<SkinReport> findLatestByUserId(Long userId) {
        return jpaRepository.findFirstByUserIdOrderByAnalyzedAtDesc(userId).map(SkinReportJpaEntity::toDomain);
    }


    @Override
    public List<String> findRawIdsByUserId(Long userId) {
        return jpaRepository.findRawIdsByUserId(userId);
    }

    @Override
    public int deleteAllByUserId(Long userId) {
        return jpaRepository.deleteAllByUserId(userId);
    }
}
