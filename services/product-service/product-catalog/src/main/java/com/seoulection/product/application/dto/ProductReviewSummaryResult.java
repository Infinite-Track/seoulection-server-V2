package com.seoulection.product.application.dto;

/** 원본 리뷰의 고유 건수는 수집 데이터에 없으므로, 태그에 집계된 실제 언급 수를 제공한다. */
public record ProductReviewSummaryResult(
        int reviewCategoryCount,
        int positiveMentionCount,
        int negativeMentionCount,
        int taggedMentionCount,
        int creatorReviewCount
) {}
