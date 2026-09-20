package com.seoulection.product.domain.entity;

import java.util.Map;

/** INCI 분석 effects의 target 값(예: "hydration")별 고정 설명 문구(영문). */
public final class EffectDescriptions {

    private static final Map<String, String> DESCRIPTIONS = Map.ofEntries(
            Map.entry("hydration", "Refills water so your skin stays comfortably hydrated."),
            Map.entry("barrier_repair", "Repairs a damaged skin barrier so it holds up against outside irritants."),
            Map.entry("anti_hyperpigmentation", "Fades pigmentation and evens out your skin tone."),
            Map.entry("anti_wrinkle", "Helps soften wrinkles and improve elasticity."),
            Map.entry("brightening", "Cuts dullness and brings back a livelier tone."),
            Map.entry("photoprotection", "Shields your skin from UV light."),
            Map.entry("antioxidant", "Protects against free radicals to help slow visible aging."),
            Map.entry("wound_healing", "Helps wounds and blemished areas recover."),
            Map.entry("anti_acne", "Calms breakouts and helps keep them from coming back."),
            Map.entry("anti_aging", "Helps slow signs of aging and hold on to elasticity."),
            Map.entry("anti_inflammatory", "Settles inflammation and redness."),
            Map.entry("antimicrobial", "Holds back harmful bacteria on the surface to prevent breakouts."),
            Map.entry("collagen_stimulating", "Encourages collagen production to build firmer skin."),
            Map.entry("elasticity", "Boosts elasticity for a firmer texture."),
            Map.entry("exfoliating", "Clears away built-up dead skin for a smoother texture."),
            Map.entry("soothing", "Soothes reactive skin back to comfort.")
    );

    private EffectDescriptions() {
    }

    /** 알려지지 않은 target이면 null을 반환한다(화면에서는 라벨만 보여주면 된다). */
    public static String describe(String target) {
        if (target == null) return null;
        String key = target.trim().toLowerCase().replace(' ', '_').replace('-', '_');
        return DESCRIPTIONS.get(key);
    }
}
