package com.seoulection.skin.application.dto.result;

import com.seoulection.skin.domain.enums.SkinCategory;
import com.seoulection.skin.domain.vo.CategoryScore;

/**
 * 응답에 실리는 지표 한 줄 — 저장 항목 {@link CategoryScore}에 사용자 노출용 표기({@code label})를 붙인 것.
 * 표기는 저장하지 않고 {@link SkinCategory} 에서 매번 만든다.
 */
public record SkinCategoryResult(String key, String label, double score, String level) {

    public static SkinCategoryResult from(CategoryScore score) {
        return new SkinCategoryResult(score.key(), SkinCategory.labelOf(score.key()), score.score(), score.level());
    }
}
