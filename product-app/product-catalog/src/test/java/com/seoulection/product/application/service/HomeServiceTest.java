package com.seoulection.product.application.service;

import com.seoulection.product.application.dto.HomeResult;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.application.port.out.ProductCatalogRepository;
import com.seoulection.product.application.port.out.FirstPickProductReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class HomeServiceTest {

    @Mock
    ProductCatalogRepository productCatalogRepository;

    @Mock
    FirstPickProductReader firstPickProductReader;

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
        given(firstPickProductReader.findFirstPickProductIds(null, Set.of(
                "trending-product", "clean-product", "new-product", "sunscreen-product"
        ))).willReturn(Set.of());

        HomeResult result = homeService.getHome(null);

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
        assertThat(result.sections().get(3).items().get(0).product().productId())
                .isEqualTo("sunscreen-product");
        assertThat(result.sections())
                .flatExtracting(section -> section.items())
                .noneMatch(item -> item.recommended());

        then(productCatalogRepository).should().findTrending(12);
        then(productCatalogRepository).should().findCleanAndSafe(12);
        then(productCatalogRepository).should().findNewest(12);
        then(productCatalogRepository).should().findLatestSunscreens(12);
    }

    @Test
    @DisplayName("로그인한 유저가 처음 추천받은 상품에만 recommended 표시를 붙인다")
    void getHome_marksRecommendedProducts() {
        given(productCatalogRepository.findTrending(12))
                .willReturn(List.of(product("recommended-product"), product("other-product")));
        given(productCatalogRepository.findCleanAndSafe(12))
                .willReturn(List.of(product("recommended-product")));
        given(productCatalogRepository.findNewest(12)).willReturn(List.of());
        given(productCatalogRepository.findLatestSunscreens(12)).willReturn(List.of());
        given(firstPickProductReader.findFirstPickProductIds(
                7L, Set.of("recommended-product", "other-product")
        )).willReturn(Set.of("recommended-product"));

        HomeResult result = homeService.getHome(7L);

        assertThat(result.sections().get(0).items())
                .extracting(item -> item.recommended())
                .containsExactly(true, false);
        assertThat(result.sections().get(1).items().get(0).recommended()).isTrue();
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
