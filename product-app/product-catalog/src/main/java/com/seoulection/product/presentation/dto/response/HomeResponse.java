package com.seoulection.product.presentation.dto.response;

import com.seoulection.product.application.dto.HomeResult;

import java.util.List;

public record HomeResponse(
        List<HomeSectionResponse> sections
) {
    public static HomeResponse from(HomeResult result) {
        return new HomeResponse(
                result.sections().stream()
                        .map(HomeSectionResponse::from)
                        .toList()
        );
    }
}
