package com.seoulection.survey.application.service;

import com.seoulection.survey.domain.entity.SkinTypeRule;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 통합본 V2.4 6장의 피부타입 규칙. 절단점은 V17 초깃값(50/75/40). */
class SkinTypeClassifierTest {

    private static final SkinTypeRule RULE = SkinTypeRule.DEFAULT;

    @Test
    @DisplayName("T존·볼 모두 기름지면 oily")
    void oily() {
        var r = SkinTypeClassifier.classify(RULE, 25, 50, 80, "dry");
        assertThat(r.code()).isEqualTo("oily");
        assertThat(r.source()).isEqualTo(SkinTypeClassifier.Source.COMPUTED);
    }

    @Test
    @DisplayName("T존은 기름지고 볼은 아니면 combination")
    void combination() {
        assertThat(SkinTypeClassifier.classify(RULE, 50, 75, 80, null).code()).isEqualTo("combination");
    }

    @Test
    @DisplayName("둘 다 기름지지 않으면 건조감으로 dry/normal 을 가른다")
    void dryOrNormal() {
        assertThat(SkinTypeClassifier.classify(RULE, 75, 100, 30, null).code()).isEqualTo("dry");
        assertThat(SkinTypeClassifier.classify(RULE, 100, 75, 40, null).code()).isEqualTo("normal");
    }

    @Test
    @DisplayName("둘 다 기름지지 않은데 건조감 점수가 없으면 계산 못 한다 → 자기 선언")
    void dryOrNormalNeedsWater() {
        var r = SkinTypeClassifier.classify(RULE, 100, 100, null, "normal");
        assertThat(r.code()).isEqualTo("normal");
        assertThat(r.source()).isEqualTo(SkinTypeClassifier.Source.SELF_DECLARED);
    }

    @Test
    @DisplayName("경계 조합(T존 75·볼 50, 볼이 T존보다 기름짐)은 자기 선언으로 돌아간다")
    void borderlineFallsBackToSelfDeclared() {
        assertThat(SkinTypeClassifier.classify(RULE, 75, 50, 80, "combination").code()).isEqualTo("combination");
        assertThat(SkinTypeClassifier.classify(RULE, 75, 50, 80, null).code()).isNull();
        assertThat(SkinTypeClassifier.classify(RULE, 75, 50, 80, null).source()).isNull();
    }

    @Test
    @DisplayName("T존·볼 답이 없으면 자기 선언, 그것도 없으면 null")
    void missingAnswers() {
        assertThat(SkinTypeClassifier.classify(RULE, null, 50, 80, "oily").code()).isEqualTo("oily");
        assertThat(SkinTypeClassifier.classify(RULE, null, null, null, null).code()).isNull();
    }

    @Test
    @DisplayName("어드민이 자기 선언 우선을 켜면 자기 선언이 있을 때 계산값을 쓰지 않는다")
    void preferSelfDeclared() {
        var rule = new SkinTypeRule("T", "U", 50, 75, 40, true);
        var r = SkinTypeClassifier.classify(rule, 25, 25, 80, "dry");
        assertThat(r.code()).isEqualTo("dry");
        assertThat(r.source()).isEqualTo(SkinTypeClassifier.Source.SELF_DECLARED);
        // 자기 선언이 없으면 계산값
        assertThat(SkinTypeClassifier.classify(rule, 25, 25, 80, null).code()).isEqualTo("oily");
    }

    @Test
    @DisplayName("규칙 값 검증 — 범위 밖이거나 oilyMax ≥ clearMin 이면 거부")
    void ruleValidation() {
        assertThatThrownBy(() -> new SkinTypeRule("T", "U", 75, 50, 40, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SkinTypeRule("T", "U", 50, 101, 40, false)).isInstanceOf(IllegalArgumentException.class);
    }
}
