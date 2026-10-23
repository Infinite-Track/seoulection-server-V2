package com.seoulection.demo.application.service;

import com.seoulection.demo.application.port.out.DemoFaceProfileRepository;
import com.seoulection.demo.domain.entity.DemoFaceProfile;
import com.seoulection.skin.application.port.out.SkinScorePolicyRepository;
import com.seoulection.skin.application.service.SkinScoreCombiner;
import com.seoulection.skin.domain.entity.SkinScorePolicy;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class DemoRecommendationInputServiceTest {

    @Mock DemoFaceProfileRepository profiles;
    @Mock SkinScorePolicyRepository policies;
    @Mock SkinScoreCombiner combiner;
    @InjectMocks DemoRecommendationInputService service;

    private static SkinScorePolicy policy(String key) {
        return new SkinScorePolicy(key, key, 1.0, 0.0, 0.7, 0.3, 0.7, "v1", 0.5, 0.25, 0.75);
    }

    @Test
    @DisplayName("★ 얼굴을 여럿 고르면 지표마다 가장 낮은 점수를 쓰고, 점수가 없는 지표는 0.75 로 본다")
    void usesMinimumAcrossSelectedFaces() {
        given(profiles.findActiveByCodes(List.of("DEMO_WRINKLES", "DEMO_DRYNESS"))).willReturn(List.of(
                new DemoFaceProfile("DEMO_WRINKLES", "Wrinkles", "/w.jpg", 1, true, Map.of("wrinkle_score", 0.2, "water_score", 0.75)),
                new DemoFaceProfile("DEMO_DRYNESS", "Dryness", "/d.jpg", 2, true, Map.of("water_score", 0.2, "rough_score", 0.5))));
        given(policies.findAll()).willReturn(List.of(policy("wrinkle_score"), policy("water_score"), policy("rough_score"), policy("acne_score")));
        given(combiner.combine(eq(List.of()), any())).willAnswer(inv -> inv.<SurveyDerivedInput>getArgument(1).categoryScores());

        var result = service.resolve(List.of("DEMO_WRINKLES", "DEMO_DRYNESS", "DEMO_WRINKLES"));

        ArgumentCaptor<SurveyDerivedInput> captor = ArgumentCaptor.forClass(SurveyDerivedInput.class);
        then(combiner).should().combine(eq(List.of()), captor.capture());
        assertThat(captor.getValue().categoryScores()).containsExactly(
                new CategoryScore("acne_score", 0.75), new CategoryScore("rough_score", 0.5),
                new CategoryScore("water_score", 0.2), new CategoryScore("wrinkle_score", 0.2));
        assertThat(result.profileCodes()).containsExactly("DEMO_WRINKLES", "DEMO_DRYNESS");
    }

    @Test
    @DisplayName("모르는 코드·비활성 얼굴이 섞여 있으면 거부한다(400)")
    void rejectsUnknownCodes() {
        given(profiles.findActiveByCodes(List.of("DEMO_WRINKLES", "NOPE"))).willReturn(List.of(
                new DemoFaceProfile("DEMO_WRINKLES", "Wrinkles", "/w.jpg", 1, true, Map.of())));

        assertThatThrownBy(() -> service.resolve(List.of("DEMO_WRINKLES", "NOPE")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("NOPE");
    }
}
