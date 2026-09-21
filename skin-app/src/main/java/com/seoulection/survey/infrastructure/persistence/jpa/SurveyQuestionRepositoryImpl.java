package com.seoulection.survey.infrastructure.persistence.jpa;

import com.seoulection.survey.domain.entity.SurveyQuestion;
import com.seoulection.survey.domain.repository.SurveyQuestionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/** 문항 마스터 포트의 JPA <b>어댑터</b>. */
@Repository
@RequiredArgsConstructor
public class SurveyQuestionRepositoryImpl implements SurveyQuestionRepository {

    private final SurveyQuestionJpaRepository jpaRepository;

    @Override
    public List<SurveyQuestion> findAllOrdered() {
        return jpaRepository.findAllByOrderBySortOrderAscQuestionKeyAsc().stream()
                .map(SurveyQuestionJpaEntity::toDomain)
                .toList();
    }
}
