package com.seoulection.like.application.dto;

public record ProductLikeStatusResult(
        String productId,
        boolean liked
) {
}
