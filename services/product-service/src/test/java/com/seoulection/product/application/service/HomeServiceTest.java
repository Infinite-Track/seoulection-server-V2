package com.seoulection.product.application.service;

import com.seoulection.product.application.dto.HomeResult;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class HomeServiceTest {

    @Mock
    ProductCatalogRepository productCatalogRepository;

    @InjectMocks
    HomeService homeService;

    @Test
    @DisplayName("고정된 네 가지 홈 섹션을 선정 규칙 순서대로 구성한다")
    void getHome() {
        ProductCatalogSummary trending = product("trending-product");
        ProductCatalogSummary clean = product("clean-product");
        ProductCatalogSummary newest = product("new-product");
        ProductCatalogSummary sunscreen = product("sunscreen-product");
        given(productCatalogRepository.findTrending(12)).willReturn(List.of(trending));
        given(productCatalogRepository.findCleanAndSafe(12)).willReturn(List.of(clean));
        given(productCatalogRepository.findNewest(12)).willReturn(List.of(newest));
        given(productCatalogRepository.findLatestSunscreens(12))
                .willReturn(List.of(sunscreen));

        HomeResult result = homeService.getHome();

        assertThat(result.sections())
                .extracting(section -> section.sectionId())
                .containsExactly(
                        "trending",
                        "clean-safe",
                        "new-products",
                        "summer-care"
                );
        assertThat(result.sections())
                .extracting(section -> section.title())
                .containsExactly(
                        "Trending in Korea",
                        "Clean & Safe Picks",
                        "New Products",
                        "Summer Skin Essentials"
                );
        assertThat(result.sections().get(3).items().get(0).productId())
                .isEqualTo("sunscreen-product");

        then(productCatalogRepository).should().findTrending(12);
        then(productCatalogRepository).should().findCleanAndSafe(12);
        then(productCatalogRepository).should().findNewest(12);
        then(productCatalogRepository).should().findLatestSunscreens(12);
    }

    private ProductCatalogSummary product(String id) {
        return new ProductCatalogSummary(
                id,
                id + " name",
                "Sunscreen",
                "Brand",
                null,
                10L,
                BigDecimal.ZERO,
                new BigDecimal("19.99")
        );
    }
}
