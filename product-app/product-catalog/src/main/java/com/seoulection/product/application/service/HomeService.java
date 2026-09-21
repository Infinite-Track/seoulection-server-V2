package com.seoulection.product.application.service;

import com.seoulection.product.application.dto.HomeProductItemResult;
import com.seoulection.product.application.dto.HomeResult;
import com.seoulection.product.application.port.out.FirstPickProductReader;
import com.seoulection.product.application.dto.HomeSectionResult;
import com.seoulection.product.application.dto.ProductCatalogItemResult;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.application.port.out.ProductCatalogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HomeService {

    private static final int SECTION_SIZE = 12;

    private final ProductCatalogRepository productCatalogRepository;
    private final FirstPickProductReader firstPickProductReader;

    /**
     * {@code userId}는 비회원이면 null이다 — 그때는 모든 상품의 recommended가 false다.
     *
     * <p>⚠️ 이 메서드는 트랜잭션을 열지 않는다({@code NOT_SUPPORTED}). 추천 표시 확인이 서비스 경계를 넘는 HTTP 호출이라,
     * 클래스 기본값대로 트랜잭션 안에서 부르면 그 호출이 끝날 때까지 DB 커넥션을 쥐고 있게 된다 — 추천 서버가
     * 느려지면 홈 트래픽이 커넥션 풀을 말린다. 조회는 리포지토리 호출마다 각자의 읽기 트랜잭션으로 돈다.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public HomeResult getHome(Long userId) {
        List<Section> sections = List.of(
                new Section("trending", "Trending in Korea",
                        productCatalogRepository.findTrending(SECTION_SIZE)),
                new Section("clean-safe", "Clean & Safe Picks",
                        productCatalogRepository.findCleanAndSafe(SECTION_SIZE)),
                new Section("new-products", "New Products",
                        productCatalogRepository.findNewest(SECTION_SIZE)),
                new Section("summer-care", "Summer Skin Essentials",
                        productCatalogRepository.findLatestSunscreens(SECTION_SIZE))
        );

        // 섹션마다 묻지 않고 홈에 실린 상품 전체를 한 번에 확인한다 — 서비스 경계를 넘는 호출이라 한 번으로 묶는다.
        Set<String> recommendedIds = firstPickProductReader.findFirstPickProductIds(
                userId,
                sections.stream()
                        .flatMap(section -> section.products().stream())
                        .map(ProductCatalogSummary::id)
                        .collect(Collectors.toSet())
        );

        return new HomeResult(sections.stream()
                .map(section -> section.toResult(recommendedIds))
                .toList());
    }

    private record Section(String sectionId, String title, List<ProductCatalogSummary> products) {

        HomeSectionResult toResult(Set<String> recommendedIds) {
            return new HomeSectionResult(
                    sectionId,
                    title,
                    products.stream()
                            .map(product -> new HomeProductItemResult(
                                    ProductCatalogItemResult.from(product),
                                    recommendedIds.contains(product.id())
                            ))
                            .toList()
            );
        }
    }
}
