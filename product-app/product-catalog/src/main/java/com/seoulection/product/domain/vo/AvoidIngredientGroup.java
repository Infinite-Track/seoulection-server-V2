package com.seoulection.product.domain.vo;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 기피 성분 그룹 — "Silicones"처럼 소비자가 아는 단위를 INCI 이름 목록으로 펼친다.
 *
 * <p><b>이 enum이 그룹 → 성분 이름의 유일한 출처다.</b> recommendation-server는 그룹을 모르고, 여기서 펼친
 * 이름 목록({@code excluded_inci_names})만 받는다. 목록을 두 서버에 나눠 두면 반드시 어긋난다.
 *
 * <p>필터는 {@link #inciNames()}와의 <b>소문자·완전 일치</b>로만 동작한다. 부분 일치로 바꾸지 말 것 —
 * {@code %alcohol%}은 cetearyl alcohol(보습 성분)까지 걸러 크림류 대부분이 목록에서 사라진다.
 *
 * <p>{@code candidatePattern}은 <b>필터에 쓰이지 않는다.</b> 신제품이 목록에 없는 이름(예: peg-12 dimethicone)을
 * 들고 왔을 때 조용히 통과하지 않도록, 패턴에는 걸리는데 {@link #inciNames()}에도 {@code knownNonMembers}에도
 * 없는 이름을 {@code AvoidIngredientDriftMonitor}가 경고로 남기는 데만 쓴다. 경고가 뜨면 사람이 둘 중 한쪽에 넣는다.
 *
 * <p>여기에는 <b>검수 없이 확정할 수 있는 그룹만</b> 둔다. 에센셜 오일처럼 패턴에 캐리어 오일(olive oil,
 * soybean oil)이 섞여 나오는 그룹은 사람이 고른 목록이 생기기 전까지 넣지 않는다.
 */
public enum AvoidIngredientGroup {

    FRAGRANCE(
            "Fragrance",
            "Added scent listed as parfum or fragrance",
            Set.of("parfum", "fragrance", "fragrance (parfum)", "parfum (fragrance)", "aroma"),
            Pattern.compile("parfum|fragrance"),
            Set.of()
    ),

    /**
     * EU 화장품 규정(1223/2009 Annex III)의 표시 의무 향료 알레르겐. 규정이 목록 자체라 검수 대상이 아니다.
     * benzyl alcohol은 규정상 알레르겐이지만 보존제로 더 흔히 쓰여, 넣으면 향과 무관한 제품이 대량으로
     * 빠진다 — 의도적으로 뺐다.
     */
    FRAGRANCE_ALLERGEN(
            "Fragrance allergens",
            "Scent components such as limonene and linalool",
            Set.of(
                    "limonene", "linalool", "citral", "geraniol", "citronellol", "eugenol", "isoeugenol",
                    "farnesol", "coumarin", "benzyl benzoate", "benzyl salicylate", "benzyl cinnamate",
                    "cinnamal", "cinnamyl alcohol", "amyl cinnamal", "amylcinnamyl alcohol", "hexyl cinnamal",
                    "hydroxycitronellal", "anise alcohol", "alpha-isomethyl ionone", "methyl 2-octynoate",
                    "evernia prunastri extract", "evernia furfuracea extract", "butylphenyl methylpropional",
                    "hydroxyisohexyl 3-cyclohexene carboxaldehyde"
            ),
            null,
            Set.of()
    ),

    /** recommendation-server의 {@code DRYING_ALCOHOL_INCI_NAMES}와 같은 목록이다(설문 ALCOHOL_SENSITIVE용). */
    DRYING_ALCOHOL(
            "Drying alcohol",
            "Ethanol and denatured alcohol, not fatty alcohols",
            Set.of(
                    "alcohol", "alcohol denat", "alcohol denat.", "denatured alcohol", "sd alcohol",
                    "sd alcohol 40", "sd alcohol 40-b", "ethanol", "ethyl alcohol", "isopropyl alcohol",
                    "isopropanol"
            ),
            Pattern.compile("alcohol|ethanol|propanol"),
            // 이름에 alcohol이 들어가지만 지방 알코올(보습)·보존제·향료 알레르겐·폴리머다.
            Set.of(
                    "cetearyl alcohol", "cetyl alcohol", "stearyl alcohol", "behenyl alcohol", "arachidyl alcohol",
                    "myristyl alcohol", "lauryl alcohol", "oleyl alcohol", "isostearyl alcohol", "lanolin alcohol",
                    "c12-16 alcohols", "c14-22 alcohols", "phenoxyethanol", "benzyl alcohol",
                    "cinnamyl alcohol", "amylcinnamyl alcohol", "anise alcohol",
                    "sodium acrylate/vinyl alcohol copolymer", "polyvinyl alcohol"
            )
    ),

    /** 실리콘은 INCI 명명이 체계적이라(-methicone, -siloxane, -silsesquioxane) 패턴에 다른 계열이 섞이지 않는다. */
    SILICONE(
            "Silicones",
            "Dimethicone, cyclopentasiloxane and related",
            Set.of(
                    "dimethicone", "dimethiconol", "methicone", "cyclopentasiloxane", "cyclohexasiloxane",
                    "cyclotetrasiloxane", "cyclomethicone", "disiloxane", "trisiloxane", "amodimethicone",
                    "phenyl trimethicone", "methyl trimethicone", "caprylyl methicone", "stearyl dimethicone",
                    "cetyl dimethicone", "vinyl dimethicone", "diphenyl dimethicone", "c30-45 alkyl dimethicone",
                    "dimethicone crosspolymer", "dimethicone/vinyl dimethicone crosspolymer",
                    "vinyl dimethicone/methicone silsesquioxane crosspolymer",
                    "polymethylsilsesquioxane", "polypropylsilsesquioxane",
                    "polyglyceryl-3 polydimethylsiloxyethyl dimethicone",
                    "lauryl polyglyceryl-3 polydimethylsiloxyethyl dimethicone",
                    "peg-10 dimethicone", "peg-12 dimethicone", "cetyl peg/ppg-10/1 dimethicone",
                    "lauryl peg-9 polydimethylsiloxyethyl dimethicone", "dimethicone/peg-10/15 crosspolymer"
            ),
            Pattern.compile("methicon|siloxane|silsesquioxane"),
            Set.of()
    );

    private final String label;
    private final String description;
    private final Set<String> inciNames;
    private final Pattern candidatePattern;
    private final Set<String> knownNonMembers;

    AvoidIngredientGroup(
            String label,
            String description,
            Set<String> inciNames,
            Pattern candidatePattern,
            Set<String> knownNonMembers
    ) {
        this.label = label;
        this.description = description;
        this.inciNames = inciNames;
        this.candidatePattern = candidatePattern;
        this.knownNonMembers = knownNonMembers;
    }

    public static Optional<AvoidIngredientGroup> fromCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        String normalized = code.trim();
        return Arrays.stream(values())
                .filter(group -> group.name().equalsIgnoreCase(normalized))
                .findFirst();
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    /** 소문자 INCI 이름. 상품 성분과 완전 일치로 비교한다. */
    public Set<String> inciNames() {
        return inciNames;
    }

    /**
     * 후보 패턴에는 걸리는데 이 그룹에 넣을지 말지 <b>아직 정해지지 않은</b> 이름인지. 규정 목록처럼 닫힌
     * 그룹은 패턴이 없어 항상 false다. 애매한 이름(t-butyl alcohol 등)은 일부러
     * 넣지 않는다 — 경고로 남아 사람이 판단하게 한다.
     */
    public boolean isUnclassified(String lowerCaseInciName) {
        return candidatePattern != null
                && candidatePattern.matcher(lowerCaseInciName).find()
                && !inciNames.contains(lowerCaseInciName)
                && !knownNonMembers.contains(lowerCaseInciName);
    }
}
