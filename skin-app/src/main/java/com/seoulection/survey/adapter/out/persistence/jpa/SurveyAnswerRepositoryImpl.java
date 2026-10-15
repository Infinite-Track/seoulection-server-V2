package com.seoulection.survey.adapter.out.persistence.jpa;

import com.seoulection.survey.domain.entity.SurveyAnswer;
import com.seoulection.survey.application.port.out.SurveyAnswerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 설문 답 저장소 포트({@link SurveyAnswerRepository})의 JPA <b>어댑터</b>.
 * Spring Data 리포지토리에 위임하고, 경계에서 도메인↔영속 엔티티를 변환한다.
 */
@Repository
@RequiredArgsConstructor
public class SurveyAnswerRepositoryImpl implements SurveyAnswerRepository {

    private final SurveyAnswerJpaRepository jpaRepository;

    @Override
    public List<SurveyAnswer> saveAll(Long userId, List<SurveyAnswer> answers) {
        Map<String, SurveyAnswerJpaEntity> existingByQuestionKey = jpaRepository.findByUserId(userId).stream()
                .collect(Collectors.toMap(SurveyAnswerJpaEntity::questionKey, Function.identity()));

        List<SurveyAnswerJpaEntity> toSave = answers.stream()
                .map(answer -> {
                    SurveyAnswerJpaEntity existing = existingByQuestionKey.get(answer.questionKey());
                    return existing == null
                            ? SurveyAnswerJpaEntity.insert(userId, answer)
                            : existing.replace(answer);
                })
                .toList();

        return jpaRepository.saveAll(toSave).stream().map(SurveyAnswerJpaEntity::toDomain).toList();
    }

    @Override
    public List<SurveyAnswer> findByUserId(Long userId) {
        return jpaRepository.findByUserId(userId).stream().map(SurveyAnswerJpaEntity::toDomain).toList();
    }

    @Override
    public int deleteAllByUserId(Long userId) {
        return jpaRepository.deleteAllByUserId(userId);
    }
}
