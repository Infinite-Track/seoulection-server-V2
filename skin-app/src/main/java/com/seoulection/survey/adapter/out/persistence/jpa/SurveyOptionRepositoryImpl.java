package com.seoulection.survey.adapter.out.persistence.jpa;

import com.seoulection.survey.application.port.out.SurveyOptionRepository;
import com.seoulection.survey.domain.entity.SurveyOption;
import com.seoulection.survey.domain.vo.SurveyOptionCatalog;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 선택지 마스터 포트의 JPA <b>어댑터</b>. 경계에서 영속 엔티티를 도메인 카탈로그로 변환한다. */
@Repository
@RequiredArgsConstructor
public class SurveyOptionRepositoryImpl implements SurveyOptionRepository {

    private final SurveyOptionJpaRepository jpaRepository;

    @Override
    public Map<String, SurveyOptionCatalog> findCatalogs(Collection<String> questionKeys) {
        List<String> distinctKeys = questionKeys.stream().distinct().toList();
        if (distinctKeys.isEmpty()) {
            return Map.of();
        }

        Map<String, List<SurveyOption>> optionsByQuestion =
                jpaRepository.findByQuestionKeyIn(distinctKeys).stream()
                        .map(SurveyOptionJpaEntity::toDomain)
                        .collect(Collectors.groupingBy(SurveyOption::questionKey));

        Map<String, SurveyOptionCatalog> catalogs = new LinkedHashMap<>();
        for (String questionKey : distinctKeys) {
            // 정렬은 카탈로그가 책임진다(동점 tie-break 포함) — 여기서 order by를 걸면 규칙이 두 곳에 생긴다.
            catalogs.put(questionKey,
                    SurveyOptionCatalog.of(questionKey, optionsByQuestion.getOrDefault(questionKey, List.of())));
        }
        return Map.copyOf(catalogs);
    }
}
