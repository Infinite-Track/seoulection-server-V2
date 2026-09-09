package com.seoulection.product.application.dto;

import java.math.BigDecimal;

public record YoutuberReviewResult(
        String youtuberName,
        String videoUrl,
        BigDecimal adLikelihood,
        String review
) {}
