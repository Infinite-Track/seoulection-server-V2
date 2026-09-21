package com.seoulection.product.adapter.out.persistence.jpa;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.application.port.out.ProductCatalogRepository;
import com.seoulection.product.domain.vo.ProductCatalogCursor;
import com.seoulection.product.domain.vo.ProductCatalogSearchCondition;
import com.seoulection.product.domain.vo.ProductCatalogSort;
import com.seoulection.product.domain.vo.ProductIngredientFilter;
import com.seoulection.product.domain.vo.ProductPriceRange;
import com.seoulection.product.domain.vo.ProductId;
import com.seoulection.product.domain.vo.ProductUrl;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class JpaProductCatalogRepositoryTest {

    @Autowired
    ProductCatalogRepository productCatalogRepository;

    @Autowired
    ProductCatalogJpaRepository catalogJpaRepository;

    @Autowired
    EntityManager entityManager;

    @Test
    @DisplayName("상품 기본 목록을 ID 오름차순 커서로 이어서 조회한다")
    void search_defaultListWithCursor() {
        saveCatalog("product-3", "third", "Brand C", "Serum");
        saveCatalog("product-1", "first", "Brand A", "Cream");
        saveCatalog("product-2", "second", "Brand B", "Cleanser");

        List<ProductCatalogSummary> first = productCatalogRepository.search(
                new ProductCatalogSearchCondition("", "", ""),
                ProductCatalogSort.DEFAULT,
                null,
                2
        );
        List<ProductCatalogSummary> next = productCatalogRepository.search(
                new ProductCatalogSearchCondition("", "", ""),
                ProductCatalogSort.DEFAULT,
                new ProductCatalogCursor("product-2"),
                2
        );

        assertThat(first).extracting(item -> item.id())
                .containsExactly("product-1", "product-2");
        assertThat(next).extracting(item -> item.id())
                .containsExactly("product-3");
    }

    @Test
    @DisplayName("상품명과 브랜드는 부분 일치하고 카테고리는 완전 일치한다")
    void search_nameBrandAndCategory() {
        saveCatalog("product-1", "calming serum", "P.CALM", "Serum");
        saveCatalog("product-2", "cica cream", "P.CALM", "Cream");
        saveCatalog("product-3", "gentle cleanser", "Sidmool", "Cleanser");

        List<ProductCatalogSummary> byBrandAndCategory = productCatalogRepository.search(
                new ProductCatalogSearchCondition("calming", "p.calm", "Serum"),
                ProductCatalogSort.DEFAULT,
                null,
                20
        );
        List<ProductCatalogSummary> partialCategory = productCatalogRepository.search(
                new ProductCatalogSearchCondition("", "", "Ser"),
                ProductCatalogSort.DEFAULT,
                null,
                20
        );

        assertThat(byBrandAndCategory).extracting(item -> item.id())
                .containsExactly("product-1");
        assertThat(partialCategory).isEmpty();
    }

    @Test
    @DisplayName("가격 오름차순은 가격이 같으면 ID로 끊고, 가격이 없는 상품은 맨 뒤로 민다")
    void search_priceAscWithCursor() {
        saveCatalog("product-1", "mid", "Brand", "Serum", "19.99");
        saveCatalog("product-2", "cheap", "Brand", "Serum", "4.80");
        saveCatalog("product-3", "mid twin", "Brand", "Serum", "19.99");
        saveCatalog("product-4", "unpriced", "Brand", "Serum", null);

        List<ProductCatalogSummary> first = productCatalogRepository.search(
                new ProductCatalogSearchCondition("", "", ""),
                ProductCatalogSort.PRICE_ASC,
                null,
                2
        );
        // 다음 페이지 시작점은 "마지막 상품의 정렬 키 + id" — 가격이 같은 product-3을 건너뛰면 안 된다.
        List<ProductCatalogSummary> next = productCatalogRepository.search(
                new ProductCatalogSearchCondition("", "", ""),
                ProductCatalogSort.PRICE_ASC,
                new ProductCatalogCursor("product-1", new BigDecimal("19.99")),
                10
        );

        assertThat(first).extracting(item -> item.id())
                .containsExactly("product-2", "product-1");
        assertThat(next).extracting(item -> item.id())
                .containsExactly("product-3", "product-4");
    }

    @Test
    @DisplayName("가격 내림차순에서도 가격이 없는 상품은 맨 뒤로 간다")
    void search_priceDesc() {
        saveCatalog("product-1", "mid", "Brand", "Serum", "19.99");
        saveCatalog("product-2", "cheap", "Brand", "Serum", "4.80");
        saveCatalog("product-3", "unpriced", "Brand", "Serum", null);
        saveCatalog("product-4", "pricey", "Brand", "Serum", "53.00");

        List<ProductCatalogSummary> sorted = productCatalogRepository.search(
                new ProductCatalogSearchCondition("", "", ""),
                ProductCatalogSort.PRICE_DESC,
                null,
                10
        );

        assertThat(sorted).extracting(item -> item.id())
                .containsExactly("product-4", "product-1", "product-2", "product-3");
    }

    @Test
    @DisplayName("가격 범위는 양 끝을 포함하고, 범위를 걸면 가격이 없는 상품은 빠진다 — 세 정렬 모두 같은 구성")
    void search_priceRangeInclusiveAcrossSorts() {
        saveCatalog("product-1", "low edge", "Brand", "Serum", "10.00");
        saveCatalog("product-2", "inside", "Brand", "Serum", "19.99");
        saveCatalog("product-3", "high edge", "Brand", "Serum", "30.00");
        saveCatalog("product-4", "too cheap", "Brand", "Serum", "9.99");
        saveCatalog("product-5", "too pricey", "Brand", "Serum", "30.01");
        saveCatalog("product-6", "unpriced", "Brand", "Serum", null);
        ProductCatalogSearchCondition condition = new ProductCatalogSearchCondition(
                "", "", "", ProductIngredientFilter.NONE,
                new ProductPriceRange(new BigDecimal("10"), new BigDecimal("30"))
        );

        assertThat(productCatalogRepository.search(condition, ProductCatalogSort.DEFAULT, null, 20))
                .extracting(item -> item.id())
                .containsExactly("product-1", "product-2", "product-3");
        assertThat(productCatalogRepository.search(condition, ProductCatalogSort.PRICE_ASC, null, 20))
                .extracting(item -> item.id())
                .containsExactly("product-1", "product-2", "product-3");
        assertThat(productCatalogRepository.search(condition, ProductCatalogSort.PRICE_DESC, null, 20))
                .extracting(item -> item.id())
                .containsExactly("product-3", "product-2", "product-1");
    }

    @Test
    @DisplayName("가격 범위는 한쪽만 줘도 된다")
    void search_priceRangeOneSided() {
        saveCatalog("product-1", "cheap", "Brand", "Serum", "4.80");
        saveCatalog("product-2", "mid", "Brand", "Serum", "19.99");
        saveCatalog("product-3", "unpriced", "Brand", "Serum", null);

        assertThat(productCatalogRepository.search(
                new ProductCatalogSearchCondition("", "", "", ProductIngredientFilter.NONE,
                        new ProductPriceRange(new BigDecimal("5"), null)),
                ProductCatalogSort.DEFAULT, null, 20
        )).extracting(item -> item.id()).containsExactly("product-2");
        assertThat(productCatalogRepository.search(
                new ProductCatalogSearchCondition("", "", "", ProductIngredientFilter.NONE,
                        new ProductPriceRange(null, new BigDecimal("5"))),
                ProductCatalogSort.PRICE_ASC, null, 20
        )).extracting(item -> item.id()).containsExactly("product-1");
    }

    @Test
    @DisplayName("가격 범위를 건 채 가격 정렬 커서로 이어 읽어도 범위 밖 상품이 섞이지 않는다")
    void search_priceRangeWithCursor() {
        saveCatalog("product-1", "a", "Brand", "Serum", "12.00");
        saveCatalog("product-2", "b", "Brand", "Serum", "15.00");
        saveCatalog("product-3", "c", "Brand", "Serum", "18.00");
        saveCatalog("product-4", "d", "Brand", "Serum", "40.00");
        ProductCatalogSearchCondition condition = new ProductCatalogSearchCondition(
                "", "", "", ProductIngredientFilter.NONE,
                new ProductPriceRange(new BigDecimal("10"), new BigDecimal("20"))
        );

        List<ProductCatalogSummary> first = productCatalogRepository.search(condition, ProductCatalogSort.PRICE_ASC, null, 2);
        ProductCatalogSummary last = first.get(first.size() - 1);
        List<ProductCatalogSummary> next = productCatalogRepository.search(
                condition,
                ProductCatalogSort.PRICE_ASC,
                new ProductCatalogCursor(last.id(), ProductCatalogSort.PRICE_ASC.sortKeyOf(last.price())),
                10
        );

        assertThat(first).extracting(item -> item.id()).containsExactly("product-1", "product-2");
        assertThat(next).extracting(item -> item.id()).containsExactly("product-3");
    }

    @Test
    @DisplayName("가격 정렬에도 이름·브랜드·카테고리 조건이 그대로 걸린다")
    void search_priceSortKeepsFilters() {
        saveCatalog("product-1", "calming serum", "P.CALM", "Serum", "19.99");
        saveCatalog("product-2", "calming cream", "P.CALM", "Cream", "4.80");
        saveCatalog("product-3", "gentle serum", "Sidmool", "Serum", "9.90");

        List<ProductCatalogSummary> sorted = productCatalogRepository.search(
                new ProductCatalogSearchCondition("", "p.calm", "Serum"),
                ProductCatalogSort.PRICE_ASC,
                null,
                10
        );

        assertThat(sorted).extracting(item -> item.id()).containsExactly("product-1");
    }

    @Test
    @DisplayName("브랜드 필터와 가격 정렬을 함께 걸면, 그 브랜드 안에서만 가격순으로 이어 읽는다")
    void search_brandFilterWithPriceSortAcrossPages() {
        saveCatalog("product-1", "calming serum", "P.CALM", "Serum", "19.99");
        saveCatalog("product-2", "calming cream", "P.CALM", "Cream", "4.80");
        saveCatalog("product-3", "calming toner", "P.CALM", "Toner", "53.00");
        saveCatalog("product-4", "calming mist", "P.CALM", "Mist", null);
        // 다른 브랜드 — 가격이 P.CALM 상품들 사이에 끼어 있어도 결과에 섞이면 안 된다.
        saveCatalog("product-5", "gentle serum", "Sidmool", "Serum", "9.90");

        ProductCatalogSearchCondition onlyPcalm = new ProductCatalogSearchCondition("", "p.calm", "");
        List<ProductCatalogSummary> firstPage = productCatalogRepository.search(
                onlyPcalm, ProductCatalogSort.PRICE_ASC, null, 2);
        // 두 번째 페이지는 첫 페이지 마지막 상품의 (가격, id)에서 이어 읽는다.
        ProductCatalogSummary last = firstPage.get(firstPage.size() - 1);
        List<ProductCatalogSummary> secondPage = productCatalogRepository.search(
                onlyPcalm,
                ProductCatalogSort.PRICE_ASC,
                new ProductCatalogCursor(last.id(), ProductCatalogSort.PRICE_ASC.sortKeyOf(last.price())),
                10);

        assertThat(firstPage).extracting(item -> item.id())
                .containsExactly("product-2", "product-1");
        assertThat(secondPage).extracting(item -> item.id())
                .containsExactly("product-3", "product-4");
        assertThat(firstPage).extracting(item -> item.brand()).containsOnly("P.CALM");
        assertThat(secondPage).extracting(item -> item.brand()).containsOnly("P.CALM");
    }

    @Test
    @DisplayName("상품 카탈로그와 URL을 한 상세 객체로 결합한다")
    void findById_withUrl() {
        ProductCatalogJpaEntity catalog = catalogJpaRepository.saveAndFlush(ProductCatalogJpaEntity.create(
                "product-1",
                "calming serum",
                "Serum",
                "P.CALM",
                "https://image/product-1.jpg",
                25L,
                new BigDecimal("0.24000"),
                new BigDecimal("19.99"),
                "상품 상세 설명"
        ));
        entityManager.persist(ProductUrlJpaEntity.create(
                "https://shop.example/products/1", "shop.example", "US", catalog));
        entityManager.flush();
        entityManager.clear();

        ProductCatalog product = productCatalogRepository.findById(new ProductId("product-1"))
                .orElseThrow();

        assertThat(product.name()).isEqualTo("calming serum");
        assertThat(product.mentionCount()).isEqualTo(25L);
        assertThat(product.adRatio()).isEqualByComparingTo("0.24000");
        assertThat(product.price()).isEqualByComparingTo("19.99");
        assertThat(product.content()).isEqualTo("상품 상세 설명");
        assertThat(product.productUrls()).containsExactly(
                new ProductUrl("https://shop.example/products/1", "shop.example", "US"));
    }

    @Test
    @DisplayName("URL이 없는 카탈로그 상품도 상세조회할 수 있다")
    void findById_withoutUrl() {
        catalogJpaRepository.saveAndFlush(ProductCatalogJpaEntity.create(
                "product-without-url",
                "cica cream",
                "Cream",
                "Brand",
                null,
                3L,
                BigDecimal.ZERO,
                null,
                "상세 설명"
        ));
        entityManager.clear();

        ProductCatalog product = productCatalogRepository.findById(
                new ProductId("product-without-url")
        ).orElseThrow();

        assertThat(product.productUrls()).isEmpty();
    }

    private void saveCatalog(String id, String name, String brand, String category) {
        saveCatalog(id, name, brand, category, null);
    }

    private void saveCatalog(String id, String name, String brand, String category, String price) {
        catalogJpaRepository.save(ProductCatalogJpaEntity.create(
                id,
                name,
                category,
                brand,
                null,
                0L,
                BigDecimal.ZERO,
                price == null ? null : new BigDecimal(price),
                null
        ));
    }
}
