package com.seoulection.survey.domain.vo;

import java.util.List;
import java.util.Locale;

/**
 * 설문에서 <b>이름으로 직접 고른</b> 기피 성분 답({@link #QUESTION_KEY}).
 *
 * <p>다른 문항과 달리 선택지 마스터({@link SurveyOptionCatalog})가 없다 — 값이 상품 성분 이름(1,000종 이상)
 * 이라 선택지 행으로 둘 수 없다. 화면은 성분 자동완성에서 고른 이름을 보내고, 여기서는 모양만 맞춘다
 * (소문자·trim·중복 제거). 상품 필터가 같은 모양의 이름과 완전 일치로 비교하므로, 상품에 없는 이름이
 * 들어와도 아무 상품도 걸러내지 않을 뿐 해가 없다.
 *
 * <p>문항 행({@code survey_question})은 없다. 성분 그룹 문항(AVOID_INGREDIENT) 화면에 검색창으로 함께 나오고,
 * 제출은 {@code answers[]}에 이 키로 실려 온다.
 */
public final class AvoidIngredientNames {

    public static final String QUESTION_KEY = "AVOID_INGREDIENT_NAME";

    /** product 쪽 목록 필터의 상한(AvoidIngredientService)과 같다. */
    private static final int MAX_NAMES = 20;
    private static final int MAX_NAME_LENGTH = 300;

    private AvoidIngredientNames() {
    }

    public static List<String> normalize(List<String> submitted) {
        List<String> names = (submitted == null ? List.<String>of() : submitted).stream()
                .map(name -> name == null ? "" : name.trim().toLowerCase(Locale.ROOT))
                .filter(name -> !name.isEmpty())
                .distinct()
                .toList();
        if (names.size() > MAX_NAMES) {
            throw new IllegalArgumentException("You can pick up to %d ingredients to avoid.".formatted(MAX_NAMES));
        }
        if (names.stream().anyMatch(name -> name.length() > MAX_NAME_LENGTH)) {
            throw new IllegalArgumentException("That ingredient name is too long.");
        }
        return names;
    }
}
