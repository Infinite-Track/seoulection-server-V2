package com.seoulection.survey.application.service;

import com.seoulection.survey.domain.entity.SkinTypeRule;

/**
 * 설문 답으로 피부타입을 계산한다 — 통합본 V2.4 6장.
 *
 * <p>자기 선언(SKIN_TYPE_CHECK)만 쓰면 사람들이 자기 피지를 잘못 판단하는 문제(서울대 2005)가 그대로 들어온다.
 * 그래서 T존·볼 번들거림 답과 계산된 건조감 점수로 먼저 분류하고, 분류가 안 되는 조합일 때만 자기 선언으로 돌아간다.
 * 어드민이 {@link SkinTypeRule#preferSelfDeclared()}를 켜면 순서가 뒤집힌다 — 자기 선언이 있으면 그것을 쓰고,
 * 계산값은 자기 선언이 없을 때만 쓴다.
 *
 * <p>어느 문항이 T존·볼인지와 절단점은 전부 {@link SkinTypeRule}(어드민 데이터)이다. 문항 키를 코드에 박으면
 * V30에서 없앤 "키 고정"이 되돌아오므로 여기에는 키가 없다. 점수는 0~100, 높을수록 좋다(번들거림·건조감 적음).
 * 회원은 사진 피부타입을 쓰므로 실제 영향은 비회원 경로다.
 */
public final class SkinTypeClassifier {

    private SkinTypeClassifier() {
    }

    public enum Source {
        /** T존·볼·건조감 답으로 계산한 타입. */
        COMPUTED,
        /** 자기 선언(SKIN_TYPE_CHECK) 값. 계산이 안 되는 조합이거나 어드민이 자기 선언 우선으로 둔 경우. */
        SELF_DECLARED
    }

    /** @param code 소문자 코드(oily / combination / dry / normal) 또는 null. source 는 code 가 null 이면 null. */
    public record Resolution(String code, Source source) {
        static final Resolution NONE = new Resolution(null, null);
    }

    /**
     * @param tZone      T존 문항의 선택지 점수(0~100). 답 없음·모름이면 null.
     * @param cheek      볼 문항의 선택지 점수. 답 없음·모름이면 null.
     * @param waterScore 계산된 건조감 지표 점수(0~100). 지표가 안 나왔으면 null.
     * @param selfCode   SKIN_TYPE_CHECK 의 소문자 코드(이미 NOT_SURE 는 null 로 바뀐 값). 없으면 null.
     */
    public static Resolution classify(SkinTypeRule rule, Integer tZone, Integer cheek, Integer waterScore,
                                      String selfCode) {
        Resolution self = selfCode == null ? Resolution.NONE : new Resolution(selfCode, Source.SELF_DECLARED);
        if (rule.preferSelfDeclared() && selfCode != null) {
            return self;
        }
        Resolution computed = compute(rule, tZone, cheek, waterScore);
        return computed == null ? self : computed;
    }

    /** 계산이 되면 COMPUTED 결과, 안 되는 조합이면 null. */
    private static Resolution compute(SkinTypeRule rule, Integer tZone, Integer cheek, Integer waterScore) {
        if (tZone == null || cheek == null) {
            return null;
        }
        if (tZone <= rule.oilyMax() && cheek <= rule.oilyMax()) {
            return computed("oily");
        }
        if (tZone <= rule.oilyMax() && cheek >= rule.clearMin()) {
            return computed("combination");
        }
        if (tZone >= rule.clearMin() && cheek >= rule.clearMin()) {
            if (waterScore == null) {
                // 건성/일반은 건조감 없이는 못 가른다.
                return null;
            }
            return computed(waterScore < rule.dryWaterMax() ? "dry" : "normal");
        }
        // 경계 조합(T존 75·볼 50, 볼이 T존보다 기름짐 등) — 운영 규칙 5.
        return null;
    }

    private static Resolution computed(String code) {
        return new Resolution(code, Source.COMPUTED);
    }
}
