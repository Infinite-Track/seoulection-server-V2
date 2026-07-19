package com.seoulection.product.application.service;

import com.seoulection.product.application.dto.HomeResult;
import com.seoulection.product.application.dto.HomeSectionResult;
import com.seoulection.product.application.dto.ProductCatalogItemResult;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HomeService {

    private static final int SECTION_SIZE = 12;

    private final ProductCatalogRepository productCatalogRepository;

    public HomeResult getHome() {
        return new HomeResult(List.of(
                section(
                        "trending",
                        "Trending in Korea",
                        productCatalogRepository.findTrending(SECTION_SIZE)
                ),
                section(
                        "clean-safe",
                        "Clean & Safe Picks",
                        productCatalogRepository.findCleanAndSafe(SECTION_SIZE)
                ),
                section(
                        "new-products",
                        "New Products",
                        productCatalogRepository.findNewest(SECTION_SIZE)
                ),
                section(
                        "summer-care",
                        "Summer Skin Essentials",
                        productCatalogRepository.findLatestSunscreens(SECTION_SIZE)
                )
        ));
    }

    private HomeSectionResult section(
            String sectionId,
            String title,
            List<ProductCatalogSummary> products
    ) {
        return new HomeSectionResult(
                sectionId,
                title,
                products.stream()
                        .map(ProductCatalogItemResult::from)
                        .toList()
        );
    }
}
