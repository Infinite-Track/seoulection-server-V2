package com.seoulection.product.domain.entity;

import java.util.Map;

/** INCI 분석 effects의 target 값(예: "hydration")별 고정 설명 문구. */
public final class EffectDescriptions {

    private static final Map<String, String> DESCRIPTIONS = Map.ofEntries(
            Map.entry("hydration", "수분감을 채워 촉촉한 피부를 유지하도록 도와줘요."),
            Map.entry("barrier_repair", "손상된 피부 장벽을 회복시켜 외부 자극으로부터 피부를 보호해요."),
            Map.entry("anti_hyperpigmentation", "색소 침착을 옅게 해 피부 톤을 고르게 정돈해요."),
            Map.entry("anti_wrinkle", "주름을 완화하고 피부 탄력을 개선하는 데 도움을 줘요."),
            Map.entry("brightening", "칙칙함을 줄이고 피부에 생기 있는 톤을 더해줘요."),
            Map.entry("photoprotection", "자외선으로부터 피부를 보호해요."),
            Map.entry("antioxidant", "활성산소로부터 피부를 보호해 노화 신호를 줄이는 데 도움을 줘요."),
            Map.entry("wound_healing", "상처나 트러블 부위의 회복을 도와줘요."),
            Map.entry("anti_acne", "여드름·트러블을 진정시키고 재발을 줄이는 데 도움을 줘요."),
            Map.entry("anti_aging", "노화 신호를 늦추고 피부 탄력을 유지하는 데 도움을 줘요."),
            Map.entry("anti_inflammatory", "염증과 붉은기를 가라앉혀 피부를 진정시켜요."),
            Map.entry("antimicrobial", "피부 표면의 유해균 증식을 억제해 트러블을 예방해요."),
            Map.entry("collagen_stimulating", "콜라겐 생성을 촉진해 피부 탄력을 높이는 데 도움을 줘요."),
            Map.entry("elasticity", "피부 탄력을 높여 탄탄한 피부결을 만드는 데 도움을 줘요."),
            Map.entry("exfoliating", "묵은 각질을 정리해 피부결을 매끄럽게 정돈해요."),
            Map.entry("soothing", "예민해진 피부를 진정시켜 편안하게 가라앉혀요.")
    );

    private EffectDescriptions() {
    }

    /** 알려지지 않은 target이면 null을 반환한다(화면에서는 라벨만 보여주면 된다). */
    public static String describe(String target) {
        return target == null ? null : DESCRIPTIONS.get(target);
    }
}
