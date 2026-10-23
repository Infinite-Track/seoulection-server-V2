package com.seoulection.survey.domain.entity;

/**
 * 설문 답으로 피부타입을 계산하는 규칙 — 어드민이 고치는 데이터({@code survey_skin_type_rule}, 한 행, V17).
 *
 * @param tZoneQuestionKey   T존 번들거림 문항 키
 * @param cheekQuestionKey   볼 번들거림 문항 키
 * @param oilyMax            이 값 이하면 "기름진 부위"(점수 0~100, 높을수록 번들거림 적음)
 * @param clearMin           이 값 이상이면 "기름지지 않은 부위"
 * @param dryWaterMax        건조감 지표가 이 값 미만이면 건성(이상이면 일반)
 * @param preferSelfDeclared true 면 자기 선언(SKIN_TYPE_CHECK)이 있을 때 그것을 쓰고, 계산값은 자기 선언이 없을 때만 쓴다
 */
public record SkinTypeRule(String tZoneQuestionKey, String cheekQuestionKey, int oilyMax, int clearMin,
                           int dryWaterMax, boolean preferSelfDeclared) {

    /** V17 초깃값. 정책 행이 없는 환경(FK 없는 테스트 등)에서만 쓴다. */
    public static final SkinTypeRule DEFAULT =
            new SkinTypeRule("OILY_INTENSITY_CORE_V24", "OILY_INTENSITY_SITUATIONAL_V24", 50, 75, 40, false);

    public SkinTypeRule {
        requireRange(oilyMax, "oilyMax");
        requireRange(clearMin, "clearMin");
        requireRange(dryWaterMax, "dryWaterMax");
        if (oilyMax >= clearMin) {
            throw new IllegalArgumentException("oilyMax(%d) must be below clearMin(%d)".formatted(oilyMax, clearMin));
        }
    }

    private static void requireRange(int value, String name) {
        if (value < 0 || value > 100) {
            throw new IllegalArgumentException(name + " must be between 0 and 100: " + value);
        }
    }
}
