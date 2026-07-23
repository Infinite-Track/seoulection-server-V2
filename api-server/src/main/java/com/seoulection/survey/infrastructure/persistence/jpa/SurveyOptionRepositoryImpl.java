package com.seoulection.survey.infrastructure.persistence.jpa;

import com.seoulection.survey.domain.enums.SurveyQuestionKey;
import com.seoulection.survey.domain.repository.SurveyOptionRepository;
import com.seoulection.survey.domain.vo.SurveyOptionCatalog;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/** 선택지 마스터 포트의 JPA <b>어댑터</b>. 경계에서 영속 엔티티를 도메인 카탈로그로 변환한다. */
@Repository
@RequiredArgsConstructor
public class SurveyOptionRepositoryImpl implements SurveyOptionRepository {

    private final SurveyOptionJpaRepository jpaRepository;

    @Override
    public SurveyOptionCatalog findCatalog(SurveyQuestionKey questionKey) {
        // 정렬은 카탈로그가 책임진다(동점 tie-break 포함) — 여기서 order by를 걸면 규칙이 두 곳에 생긴다.
        return SurveyOptionCatalog.of(questionKey,
                jpaRepository.findByQuestionKey(questionKey).stream()
                        .map(SurveyOptionJpaEntity::toDomain)
                        .toList());
    }
}
