package com.seoulection.survey.domain.vo;

import com.seoulection.survey.domain.entity.SurveyOption;
import com.seoulection.survey.domain.enums.SurveyQuestionKey;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 한 문항의 선택지 목록 — 제출값을 <b>검증·정규화하는 도메인 규칙의 자리</b>.
 *
 * <p>선택지가 enum이던 시절엔 {@code EnumSet}이 이 일을 공짜로 해줬다(모르는 값은 역직렬화에서 걸리고,
 * 중복은 제거되고, 반복 순서는 선언 순서로 고정). 코드가 문자열이 되면서 그 셋이 전부 사라지므로
 * 여기서 <b>명시적으로</b> 되살린다. 서비스에 흩뿌리지 않고 이 VO에 가둔 이유이기도 하다.
 *
 * <p>정렬 기준은 {@code sortOrder}이고, 같은 값이면 {@code code} 사전순으로 <b>동점을 깬다</b>.
 * 관리자가 순서를 중복 입력해도 응답 배열 순서가 실행마다 흔들리지 않게 하기 위함이다.
 */
public record SurveyOptionCatalog(SurveyQuestionKey questionKey, List<SurveyOption> options) {

    private static final Comparator<SurveyOption> DISPLAY_ORDER =
            Comparator.comparingInt(SurveyOption::sortOrder).thenComparing(SurveyOption::code);

    /** 정렬을 여기서 한 번만 확정한다 — 이후 모든 순서(정규화 결과·노출 목록)가 이 순서를 따른다. */
    public static SurveyOptionCatalog of(SurveyQuestionKey questionKey, Collection<SurveyOption> options) {
        return new SurveyOptionCatalog(questionKey, options.stream().sorted(DISPLAY_ORDER).toList());
    }

    /** 화면에 내려보낼 선택지(비활성 제외). */
    public List<SurveyOption> activeOptions() {
        return options.stream().filter(SurveyOption::active).toList();
    }

    /**
     * 제출된 코드들을 검증하고 <b>중복 제거 + 노출 순서 정렬</b>해 돌려준다.
     *
     * <p>비활성(soft delete) 선택지는 <b>모르는 코드와 똑같이 거부</b>한다. 과거 응답에 남아 있는 건 읽히지만,
     * 신규 제출로는 다시 들어올 수 없어야 관리자의 "삭제"가 의미를 갖는다.
     *
     * @throws IllegalArgumentException 목록에 없거나 비활성인 코드가 섞였을 때, 또는 단독 선택 항목을
     *         다른 항목과 함께 골랐을 때. 전역 핸들러가 400 {@code INVALID_INPUT}으로 변환한다.
     */
    public List<String> normalize(Collection<String> submittedCodes) {
        Map<String, SurveyOption> selectable = new LinkedHashMap<>();
        activeOptions().forEach(o -> selectable.put(o.code(), o));

        // LinkedHashSet이 아니라 아래에서 정렬하므로 중복 제거만 하면 된다.
        List<SurveyOption> selected = submittedCodes.stream()
                .distinct()
                .map(code -> {
                    SurveyOption option = selectable.get(code);
                    if (option == null) {
                        throw new IllegalArgumentException("선택할 수 없는 항목입니다: " + code);
                    }
                    return option;
                })
                .sorted(DISPLAY_ORDER)
                .toList();

        selected.stream()
                .filter(SurveyOption::exclusive)
                .findFirst()
                .filter(exclusive -> selected.size() > 1)
                .ifPresent(exclusive -> {
                    throw new IllegalArgumentException(
                            "‘%s’은(는) 다른 항목과 함께 선택할 수 없습니다.".formatted(exclusive.label()));
                });

        return selected.stream().map(SurveyOption::code).toList();
    }
}
