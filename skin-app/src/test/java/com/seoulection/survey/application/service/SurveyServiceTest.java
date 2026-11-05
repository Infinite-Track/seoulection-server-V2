package com.seoulection.survey.application.service;

import com.seoulection.skin.application.service.SkinAnalyzerFeatureCatalog;
import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import com.seoulection.survey.application.dto.result.SurveyQuestionsResult;
import com.seoulection.survey.application.dto.result.SurveyResult;
import com.seoulection.survey.application.port.out.SurveyAnswerRepository;
import com.seoulection.survey.application.port.out.SurveyOptionRepository;
import com.seoulection.survey.application.port.out.SurveyQuestionRepository;
import com.seoulection.survey.domain.entity.SurveyAnswer;
import com.seoulection.survey.domain.entity.SurveyOption;
import com.seoulection.survey.domain.entity.SurveyQuestion;
import com.seoulection.survey.domain.entity.SurveyQuestionRole;
import com.seoulection.survey.domain.entity.SurveyQuestionTier;
import com.seoulection.survey.domain.vo.SurveyOptionCatalog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class SurveyServiceTest {

    @Mock
    SkinAnalyzerFeatureCatalog skinAnalyzerFeatureCatalog;

    @Mock
    SurveyAnswerRepository surveyAnswerRepository;

    @Mock
    SurveyOptionRepository surveyOptionRepository;

    @Mock
    SurveyQuestionRepository surveyQuestionRepository;

    @InjectMocks
    SurveyService service;

    @Test
    void findQuestions_readsAllOptionCatalogsInOneBatch() {
        SurveyQuestion first = question("Q1", 1, true);
        SurveyQuestion second = question("Q2", 2, true);
        SurveyQuestion inactive = question("Q3", 3, false);
        given(skinAnalyzerFeatureCatalog.trustedKeySet()).willReturn(Set.of());
        given(surveyQuestionRepository.findAllOrdered()).willReturn(List.of(first, second, inactive));
        given(surveyOptionRepository.findCatalogs(argThat(
                keys -> keys.size() == 2 && keys.containsAll(List.of("Q1", "Q2")))))
                .willReturn(Map.of(
                        "Q1", catalog("Q1", "A"),
                        "Q2", catalog("Q2", "B")));

        SurveyQuestionsResult result = service.findQuestions();

        assertThat(result.questions()).extracting(SurveyQuestionsResult.Question::key)
                .containsExactly("Q1", "Q2");
        assertThat(result.questions().get(0).options()).extracting(SurveyQuestionsResult.Option::code)
                .containsExactly("A");
        assertThat(result.questions().get(1).options()).extracting(SurveyQuestionsResult.Option::code)
                .containsExactly("B");
        then(surveyOptionRepository).should().findCatalogs(argThat(
                keys -> keys.size() == 2 && keys.containsAll(List.of("Q1", "Q2"))));
    }

    @Test
    void submit_readsValidationCatalogsInOneBatchAndSkipsFreeFormIngredientNames() {
        given(surveyOptionRepository.findCatalogs(argThat(
                keys -> keys.size() == 2 && keys.containsAll(List.of("AVOIDANCE", "Q1")))))
                .willReturn(Map.of(
                        "AVOIDANCE", catalog("AVOIDANCE", "PREGNANT"),
                        "Q1", catalog("Q1", "A")));
        given(surveyAnswerRepository.saveAll(eq(7L), anyList()))
                .willAnswer(invocation -> invocation.<List<SurveyAnswer>>getArgument(1));
        given(surveyQuestionRepository.findAllOrdered()).willReturn(List.of(
                question("AVOIDANCE", 1, true),
                question("Q1", 2, true),
                question("AVOID_INGREDIENT_NAME", 3, true)));
        SubmitSurveyCommand command = new SubmitSurveyCommand(
                7L,
                List.of("PREGNANT"),
                List.of(
                        new SubmitSurveyCommand.AnswerInput("Q1", List.of("A")),
                        new SubmitSurveyCommand.AnswerInput(
                                "AVOID_INGREDIENT_NAME", List.of(" Niacinamide ", "niacinamide"))));

        SurveyResult result = service.submit(command);

        assertThat(result.avoidances()).containsExactly("PREGNANT");
        assertThat(result.answers()).extracting(SurveyResult.AnswerResult::questionKey)
                .containsExactly("Q1", "AVOID_INGREDIENT_NAME");
        assertThat(result.answers().get(1).codes()).containsExactly("niacinamide");
        then(surveyOptionRepository).should().findCatalogs(argThat(
                keys -> keys.size() == 2
                        && keys.containsAll(List.of("AVOIDANCE", "Q1"))
                        && !keys.contains("AVOID_INGREDIENT_NAME")));
    }

    private static SurveyQuestion question(String key, int sortOrder, boolean active) {
        return new SurveyQuestion(
                key, key, sortOrder, active, SurveyQuestionTier.CORE,
                "feature", 100, SurveyQuestionRole.SCORE);
    }

    private static SurveyOptionCatalog catalog(String questionKey, String code) {
        return SurveyOptionCatalog.of(questionKey, List.of(
                new SurveyOption(1L, questionKey, code, code, 100, 1, true, true)));
    }
}
