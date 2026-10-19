package com.seoulection.skin.domain.enums;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ModelGradeTest {

    @Test
    @DisplayName("클래스 이름 그대로면 인덱스로, 가장 좋은 등급은 1.0, 가장 나쁜 등급은 0.0")
    void classNamesMapToIndexScale() {
        assertThat(ModelGrade.PORE.healthScoreOf("≤1")).hasValue(1.0);
        assertThat(ModelGrade.PORE.healthScoreOf("3")).hasValue(1.0 - 2.0 / 3);
        assertThat(ModelGrade.PORE.healthScoreOf("≥4")).hasValue(0.0);
        assertThat(ModelGrade.WRINKLE.healthScoreOf("0")).hasValue(1.0);
        assertThat(ModelGrade.WRINKLE.healthScoreOf("6")).hasValue(0.0);
        assertThat(ModelGrade.PIGMENT.healthScoreOf("2").getAsDouble()).isCloseTo(0.5, within(1e-9));
    }

    @Test
    @DisplayName("정답 등급 숫자를 그대로 보내도 묶음 클래스로 접는다 — 모공 1→≤1, 5→≥4, 색소 6→≥4")
    void numericGradesFoldIntoBuckets() {
        assertThat(ModelGrade.PORE.indexOf("1")).hasValue(0);
        assertThat(ModelGrade.PORE.indexOf("0")).hasValue(0);
        assertThat(ModelGrade.PORE.indexOf("5")).hasValue(3);
        assertThat(ModelGrade.PIGMENT.indexOf("6")).hasValue(4);
        assertThat(ModelGrade.WRINKLE.indexOf("9")).hasValue(6);
    }

    @Test
    @DisplayName("기대 등급(연속값)은 클래스 인덱스 스케일로 펴고, 범위 밖은 양 끝으로 접는다")
    void expectedIsLinearOnIndexScale() {
        assertThat(ModelGrade.PORE.healthScoreOfExpected(2.17)).isCloseTo(1.0 - 2.17 / 3, within(1e-9));
        assertThat(ModelGrade.WRINKLE.healthScoreOfExpected(0.0)).isEqualTo(1.0);
        assertThat(ModelGrade.PIGMENT.healthScoreOfExpected(4.0)).isEqualTo(0.0);
        assertThat(ModelGrade.PIGMENT.healthScoreOfExpected(7.5)).isEqualTo(0.0);
        assertThat(ModelGrade.PORE.healthScoreOfExpected(-2.0)).isEqualTo(1.0);
    }

    @Test
    @DisplayName("모르는 값은 빈 값")
    void unknownIsEmpty() {
        assertThat(ModelGrade.PORE.indexOf("high")).isEmpty();
        assertThat(ModelGrade.PORE.indexOf(null)).isEmpty();
        assertThat(ModelGrade.PORE.healthScoreOf("")).isEmpty();
    }
}
