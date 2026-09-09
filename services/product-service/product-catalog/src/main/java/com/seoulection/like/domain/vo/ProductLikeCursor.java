package com.seoulection.like.domain.vo;

import java.time.Instant;

public record ProductLikeCursor(
        Instant likedAt,
        String productId
) {
}
