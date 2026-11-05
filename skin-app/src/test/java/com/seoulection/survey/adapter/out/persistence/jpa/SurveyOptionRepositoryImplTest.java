package com.seoulection.survey.adapter.out.persistence.jpa;

import com.seoulection.survey.domain.entity.SurveyOption;
import com.seoulection.survey.domain.vo.SurveyOptionCatalog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class SurveyOptionRepositoryImplTest {

    @Mock
    SurveyOptionJpaRepository jpaRepository;

    @Mock
    SurveyOptionJpaEntity firstEntity;

    @Mock
    SurveyOptionJpaEntity secondEntity;

    @InjectMocks
    SurveyOptionRepositoryImpl repository;

    @Test
    void findCatalogs_readsRequestedQuestionsWithOneJpaCallAndIncludesEmptyCatalogs() {
        given(jpaRepository.findByQuestionKeyIn(argThat(
                keys -> keys.size() == 3 && keys.containsAll(List.of("Q1", "Q2", "Q3")))))
                .willReturn(List.of(firstEntity, secondEntity));
        given(firstEntity.toDomain()).willReturn(option("Q1", "B", 2));
        given(secondEntity.toDomain()).willReturn(option("Q1", "A", 1));

        Map<String, SurveyOptionCatalog> result = repository.findCatalogs(List.of("Q1", "Q2", "Q1", "Q3"));

        assertThat(result).containsOnlyKeys("Q1", "Q2", "Q3");
        assertThat(result.get("Q1").options()).extracting(SurveyOption::code).containsExactly("A", "B");
        assertThat(result.get("Q2").options()).isEmpty();
        assertThat(result.get("Q3").options()).isEmpty();
        then(jpaRepository).should().findByQuestionKeyIn(argThat(
                keys -> keys.size() == 3 && keys.containsAll(List.of("Q1", "Q2", "Q3"))));
    }

    private static SurveyOption option(String questionKey, String code, int sortOrder) {
        return new SurveyOption(1L, questionKey, code, code, 100, sortOrder, true, true);
    }
}
