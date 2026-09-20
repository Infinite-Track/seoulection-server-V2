package com.seoulection.like.application.dto;

import java.util.List;

public record ProductLikeHistorySliceResult(
        List<ProductLikeHistoryItemResult> items,
        String nextCursor,
        boolean hasNext
) {
}
