package com.seoulection.product.domain.vo;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class AvoidIngredientGroupTest {

    @ParameterizedTest
    @EnumSource(AvoidIngredientGroup.class)
    @DisplayName("성분 이름은 필터의 비교식(lower·trim)과 같은 모양이어야 일치한다")
    void inciNames_areLowerCaseAndTrimmed(AvoidIngredientGroup group) {
        assertThat(group.inciNames())
                .isNotEmpty()
                .allSatisfy(name -> assertThat(name).isEqualTo(name.trim().toLowerCase()));
    }

    @Test
    @DisplayName("건조 알코올 그룹은 지방 알코올·보존제를 포함하지 않는다")
    void dryingAlcohol_excludesFattyAlcohols() {
        assertThat(AvoidIngredientGroup.DRYING_ALCOHOL.inciNames())
                .contains("ethanol", "alcohol denat.")
                .doesNotContain("cetearyl alcohol", "cetyl alcohol", "phenoxyethanol", "benzyl alcohol");
    }

    @Test
    @DisplayName("후보 패턴에 걸리는데 어느 쪽으로도 확정되지 않은 이름만 미분류다")
    void isUnclassified() {
        AvoidIngredientGroup alcohol = AvoidIngredientGroup.DRYING_ALCOHOL;

        assertThat(alcohol.isUnclassified("ethanol")).isFalse();            // 그룹 성분
        assertThat(alcohol.isUnclassified("cetearyl alcohol")).isFalse();   // 아님으로 확정
        assertThat(alcohol.isUnclassified("glycerin")).isFalse();           // 패턴에 안 걸림
        assertThat(alcohol.isUnclassified("t-butyl alcohol")).isTrue();
        assertThat(AvoidIngredientGroup.SILICONE.isUnclassified("peg-8 dimethicone")).isTrue();
        // 규정 목록처럼 닫힌 그룹은 감시하지 않는다.
        assertThat(AvoidIngredientGroup.FRAGRANCE_ALLERGEN.isUnclassified("limonene oxide")).isFalse();
    }

    @Test
    @DisplayName("그룹 코드는 대소문자·공백을 가리지 않는다")
    void fromCode() {
        assertThat(AvoidIngredientGroup.fromCode(" silicone ")).contains(AvoidIngredientGroup.SILICONE);
        assertThat(AvoidIngredientGroup.fromCode("NONE")).isEmpty();
        assertThat(AvoidIngredientGroup.fromCode(null)).isEmpty();
    }
}
