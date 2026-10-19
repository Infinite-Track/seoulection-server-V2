package com.seoulection.skin.domain.enums;

import java.util.List;
import java.util.OptionalInt;

/**
 * 자체 모델(skin_analysis_ai v2)의 순서형 등급 — 항목마다 클래스 목록이 다르다(모델 배포 메타 {@code meta.json}).
 * 숫자가 클수록 나쁘다. 0~1 건강도로 바꿀 때는 클래스 인덱스를 {@code 1 - index / (클래스 수 - 1)} 로 편다.
 *
 * <p>등급 문자열은 클래스 이름 그대로("≤1", "2", "≥4")가 정상이지만, 워커가 정답 등급 숫자("1", "5")를 그대로 보내도
 * 받아 준다 — 묶음 클래스("≤1"=0·1, "≥4"=4 이상)로 접는다.
 */
public enum ModelGrade {

    /** 볼 모공 등급: 정답 0~5 를 4클래스로 묶었다. */
    PORE(List.of("≤1", "2", "3", "≥4"), 1, 4),
    /** 주름 등급 0~6. */
    WRINKLE(List.of("0", "1", "2", "3", "4", "5", "6"), 0, 6),
    /** 색소 등급: 정답 0~ 를 5클래스로 묶었다(4 이상은 "≥4"). */
    PIGMENT(List.of("0", "1", "2", "3", "≥4"), 0, 4);

    private final List<String> classes;
    private final int lowestNumeric;   // 이 숫자 이하는 첫 클래스
    private final int highestNumeric;  // 이 숫자 이상은 마지막 클래스

    ModelGrade(List<String> classes, int lowestNumeric, int highestNumeric) {
        this.classes = classes;
        this.lowestNumeric = lowestNumeric;
        this.highestNumeric = highestNumeric;
    }

    /** 등급 문자열 → 클래스 인덱스(0 = 가장 좋음). 모르는 값이면 빈 값. */
    public OptionalInt indexOf(String grade) {
        if (grade == null) {
            return OptionalInt.empty();
        }
        String trimmed = grade.strip();
        int exact = classes.indexOf(trimmed);
        if (exact >= 0) {
            return OptionalInt.of(exact);
        }
        try {
            int numeric = Integer.parseInt(trimmed);
            if (numeric <= lowestNumeric) {
                return OptionalInt.of(0);
            }
            if (numeric >= highestNumeric) {
                return OptionalInt.of(classes.size() - 1);
            }
            int fromNumber = classes.indexOf(Integer.toString(numeric));
            return fromNumber >= 0 ? OptionalInt.of(fromNumber) : OptionalInt.empty();
        } catch (NumberFormatException e) {
            return OptionalInt.empty();
        }
    }

    /**
     * 기대 등급(연속값, 클래스 인덱스 스케일) → 0.0~1.0 건강도. 등급 문자열보다 촘촘하다 — 모델이 주는 {@code expected} 를
     * 우선 쓴다. 범위 밖 값은 양 끝으로 접는다.
     */
    public double healthScoreOfExpected(double expected) {
        double max = classes.size() - 1;
        double clamped = Math.max(0.0, Math.min(max, expected));
        return 1.0 - clamped / max;
    }

    /** 등급 문자열 → 0.0~1.0 건강도(높을수록 좋음). 모르는 값이면 빈 값. */
    public java.util.OptionalDouble healthScoreOf(String grade) {
        OptionalInt index = indexOf(grade);
        if (index.isEmpty()) {
            return java.util.OptionalDouble.empty();
        }
        return java.util.OptionalDouble.of(1.0 - (double) index.getAsInt() / (classes.size() - 1));
    }
}
