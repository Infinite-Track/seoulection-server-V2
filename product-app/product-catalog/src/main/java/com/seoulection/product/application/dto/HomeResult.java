package com.seoulection.product.application.dto;

import java.util.List;

public record HomeResult(
        List<HomeSectionResult> sections
) {
}
