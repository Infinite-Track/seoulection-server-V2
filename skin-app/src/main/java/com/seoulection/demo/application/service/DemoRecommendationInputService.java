package com.seoulection.demo.application.service;

import com.seoulection.demo.application.port.out.DemoFaceProfileRepository;
import com.seoulection.demo.domain.entity.DemoFaceProfile;
import com.seoulection.skin.application.port.out.SkinScorePolicyRepository;
import com.seoulection.skin.application.service.SkinScoreCombiner;
import com.seoulection.skin.domain.entity.SkinScorePolicy;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 광고 유입 비회원의 <b>데모 얼굴</b> 추천 입력 — 사진을 찍기 전에 "비슷한 상태의 얼굴"을 골라 체험하는 경로(V20).
 * recommendation-app 이 {@code POST /api/v1/products/guest-demo-recommend} 를 처리하면서 부른다.
 *
 * <p>지표 점수는 어드민이 얼굴마다 정한 예시값이고, 복수 선택이면 지표마다 <b>최솟값</b>을 쓴다("주름 + 건조"를 고르면
 * 둘 다 고민으로 잡힌다). Good/Okay/Bad 는 설문 경계로 판정한다(설문과 같은 0~1 예시 점수라서). 저장되는 것은 없다.
 */
@Service
@RequiredArgsConstructor
public class DemoRecommendationInputService {

    private final DemoFaceProfileRepository demoFaceProfileRepository;
    private final SkinScorePolicyRepository skinScorePolicyRepository;
    private final SkinScoreCombiner skinScoreCombiner;

    /** @param categories 등급 판정까지 붙은 지표 10개. @param profileCodes 실제로 쓴(활성) 얼굴 코드, 중복 제거. */
    /** categories: 화면용(원점수·등급), recommendationCategories: 추천 계산용(경계에 맞춰 편 점수). */
    public record Result(List<CategoryScore> categories, List<CategoryScore> recommendationCategories,
                         List<String> profileCodes) {
    }

    /** 모르는 코드·비활성 얼굴이 섞여 있으면 400 — 비회원이 보낸 값이라 조용히 빼지 않는다. */
    public Result resolve(List<String> profileCodes) {
        List<String> codes = profileCodes.stream().distinct().toList();
        List<DemoFaceProfile> profiles = demoFaceProfileRepository.findActiveByCodes(codes);
        if (profiles.size() != codes.size()) {
            Set<String> found = profiles.stream().map(DemoFaceProfile::code).collect(Collectors.toSet());
            List<String> unknown = codes.stream().filter(c -> !found.contains(c)).toList();
            throw new IllegalArgumentException("Unknown or inactive demo face: " + unknown);
        }

        List<CategoryScore> demoScores = skinScorePolicyRepository.findAll().stream()
                .sorted(Comparator.comparing(SkinScorePolicy::featureKey))
                .map(policy -> new CategoryScore(policy.featureKey(),
                        profiles.stream().mapToDouble(p -> p.scoreOf(policy.featureKey())).min()
                                .orElse(DemoFaceProfile.DEFAULT_SCORE)))
                .toList();
        // 등급은 설문 경계로 — 병합기에 설문 입력으로 넘기면 같은 규칙으로 판정된다.
        SurveyDerivedInput demoInput = new SurveyDerivedInput(List.of(), demoScores, null, Set.of());
        return new Result(skinScoreCombiner.combine(List.of(), demoInput),
                skinScoreCombiner.combineForRecommendation(List.of(), demoInput), codes);
    }
}
