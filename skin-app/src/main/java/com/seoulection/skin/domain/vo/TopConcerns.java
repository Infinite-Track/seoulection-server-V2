package com.seoulection.skin.domain.vo;

import com.seoulection.skin.domain.enums.SkinCategory;

import java.util.Comparator;
import java.util.List;

/**
 * 핵심 고민 Top 3 — 점수가 낮은 지표부터.
 *
 * <p>저장하지 않고 <b>설문과 합친 최종 지표</b>에서 조회 때 뽑는다. 사진 값만으로 저장 시점에 뽑으면
 * 설문이 깎은 수분·유분이 반영되지 않고, 사진 지표가 셋뿐인 분석기(자체 모델)에서는 "셋 중 낮은 셋"이 돼 의미가 없다.
 *
 * <p>동점은 {@link SkinCategory} 선언 순서로 가른다(결정성 확보용 임시 규칙 — enum 주석 참조). enum 에 없는 키는 맨 뒤.
 */
public final class TopConcerns {

    public static final int LIMIT = 3;

    private TopConcerns() {
    }

    public static List<String> of(List<CategoryScore> categories) {
        return categories.stream()
                .sorted(Comparator.comparingDouble(CategoryScore::score)
                        .thenComparingInt(c -> SkinCategory.fromKey(c.key()).map(Enum::ordinal).orElse(Integer.MAX_VALUE)))
                .limit(LIMIT)
                .map(CategoryScore::key)
                .toList();
    }
}
