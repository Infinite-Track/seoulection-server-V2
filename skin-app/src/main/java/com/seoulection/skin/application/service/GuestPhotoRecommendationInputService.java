package com.seoulection.skin.application.service;

import com.seoulection.skin.domain.enums.PhotoAnalysisProvider;
import com.seoulection.skin.domain.enums.SkinCategory;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import com.seoulection.survey.application.service.SurveyFeatureResolver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

/**
 * 비회원 사진 추천의 입력 계산 — 광고 유입 비회원이 방금 받은 사진 지표(브라우저가 들고 있다가 보낸다)와, 있으면 설문 답을 합친다.
 * 아무것도 저장하지 않는다(사진·지표·설문 모두 요청 처리 중에만 쓴다).
 *
 * <ol>
 *   <li>사진 지표는 비회원 분석기({@code skin.guest-analyzer})가 <b>믿는 지표만</b> 남긴다({@link PhotoAnalysisProvider}).
 *       클라이언트가 보낸 값이라 그 밖의 키는 버린다 — 자체 모델이면 모공·주름·색소뿐이다.</li>
 *   <li>설문 답·기피 항목이 있으면 회원과 같은 규칙({@link SkinScoreCombiner})으로 합친다. 없으면 사진 지표만으로(등급 판정만 붙여).</li>
 *   <li>피부 타입은 설문({@code SKIN_TYPE_CHECK})이 우선이고, 없으면 클라이언트가 보낸 값(AILabTools 가 추정한 값). 둘 다 없으면 null.</li>
 * </ol>
 */
@Service
public class GuestPhotoRecommendationInputService {

    private final SurveyFeatureResolver surveyFeatureResolver;
    private final SkinScoreCombiner skinScoreCombiner;
    private final List<String> trustedCategoryKeys;

    public GuestPhotoRecommendationInputService(SurveyFeatureResolver surveyFeatureResolver,
                                                SkinScoreCombiner skinScoreCombiner,
                                                @Value("${skin.guest-analyzer}") String guestAnalyzer) {
        this.surveyFeatureResolver = surveyFeatureResolver;
        this.skinScoreCombiner = skinScoreCombiner;
        this.trustedCategoryKeys = PhotoAnalysisProvider.fromCode(guestAnalyzer)
                .orElseThrow(() -> new IllegalStateException(
                        "skin.guest-analyzer(SKIN_GUEST_ANALYZER) 는 mock / ailabtools / model 중 하나여야 한다: " + guestAnalyzer))
                .trustedCategoryKeys();
    }

    public Result resolve(String skinTypeCode, List<CategoryScore> photoCategories,
                          List<String> avoidances, List<SubmitSurveyCommand.AnswerInput> answers) {
        photoCategories.forEach(GuestPhotoRecommendationInputService::requireValid);
        Set<String> trusted = Set.copyOf(trustedCategoryKeys);
        List<CategoryScore> trustedPhoto = photoCategories.stream()
                .filter(c -> trusted.contains(c.key()))
                .map(c -> new CategoryScore(c.key(), c.score()))
                .toList();

        SurveyDerivedInput survey = answers.isEmpty() && avoidances.isEmpty()
                ? SurveyDerivedInput.of(List.of(), List.of())
                : surveyFeatureResolver.resolveFromSubmission(avoidances, answers);
        String finalSkinType = survey.skinTypeCode() != null ? survey.skinTypeCode() : blankToNull(skinTypeCode);
        return new Result(finalSkinType, skinScoreCombiner.combine(trustedPhoto, survey), survey.avoidances(),
                survey.avoidIngredientGroups(), survey.avoidIngredientNames(),
                trustedPhoto.stream().map(CategoryScore::key).toList());
    }

    /** 모르는 지표 키나 0~1 밖의 점수는 400 — 비회원이 보낸 값이라 그대로 계산에 넣지 않는다. */
    private static void requireValid(CategoryScore category) {
        if (category == null || SkinCategory.fromKey(category.key()).isEmpty()
                || Double.isNaN(category.score()) || category.score() < 0.0 || category.score() > 1.0) {
            throw new IllegalArgumentException("Invalid photo category.");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    /**
     * @param categories          추천에 쓸 최종 지표(사진 + 설문, 등급 판정 포함)
     * @param trustedCategoryKeys 이 가운데 사진에서 온 지표
     */
    public record Result(String skinTypeCode, List<CategoryScore> categories, List<String> avoidances,
                         List<String> avoidIngredientGroups, List<String> avoidIngredientNames,
                         List<String> trustedCategoryKeys) {
    }
}
