package com.seoulection.survey.infrastructure.persistence.jpa;

import com.seoulection.survey.domain.entity.SurveyResponse;
import com.seoulection.survey.domain.repository.SurveyResponseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 설문 응답 저장소 포트({@link SurveyResponseRepository})의 JPA <b>어댑터</b>.
 * Spring Data 리포지토리에 위임하고, 경계에서 도메인↔영속 엔티티를 변환한다.
 */
@Repository
@RequiredArgsConstructor
public class SurveyResponseRepositoryImpl implements SurveyResponseRepository {

    private final SurveyResponseJpaRepository jpaRepository;

    @Override
    public SurveyResponse save(SurveyResponse response) {
        return jpaRepository.save(SurveyResponseJpaEntity.fromDomain(response)).toDomain();
    }

    @Override
    public Optional<SurveyResponse> findByUserId(Long userId) {
        return jpaRepository.findById(userId).map(SurveyResponseJpaEntity::toDomain);
    }
}
