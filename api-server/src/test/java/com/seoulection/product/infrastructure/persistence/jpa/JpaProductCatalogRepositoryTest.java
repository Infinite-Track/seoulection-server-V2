package com.seoulection.product.infrastructure.persistence.jpa;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import com.seoulection.product.domain.vo.ProductCatalogCursor;
import com.seoulection.product.domain.vo.ProductCatalogSearchCondition;
import com.seoulection.product.domain.vo.ProductId;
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
                null,
                2
        );
        List<ProductCatalogSummary> next = productCatalogRepository.search(
                new ProductCatalogSearchCondition("", "", ""),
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
                null,
                20
        );
        List<ProductCatalogSummary> partialCategory = productCatalogRepository.search(
                new ProductCatalogSearchCondition("", "", "Ser"),
                null,
                20
        );

        assertThat(byBrandAndCategory).extracting(item -> item.id())
                .containsExactly("product-1");
        assertThat(partialCategory).isEmpty();
    }

    @Test
    @DisplayName("상품 카탈로그와 URL을 한 상세 객체로 결합한다")
    void findById_withUrl() {
        ProductUrlJpaEntity url = ProductUrlJpaEntity.create(
                "https://shop.example/products/1",
                "shop.example"
        );
        entityManager.persist(url);
        entityManager.flush();
        catalogJpaRepository.saveAndFlush(ProductCatalogJpaEntity.create(
                "product-1",
                "calming serum",
                "Serum",
                "P.CALM",
                "https://image/product-1.jpg",
                25L,
                new BigDecimal("0.24000"),
                "상품 상세 설명",
                url.id()
        ));
        entityManager.clear();

        ProductCatalog product = productCatalogRepository.findById(new ProductId("product-1"))
                .orElseThrow();

        assertThat(product.name()).isEqualTo("calming serum");
        assertThat(product.mentionCount()).isEqualTo(25L);
        assertThat(product.adRatio()).isEqualByComparingTo("0.24000");
        assertThat(product.content()).isEqualTo("상품 상세 설명");
        assertThat(product.productUrl().url())
                .isEqualTo("https://shop.example/products/1");
        assertThat(product.productUrl().domain()).isEqualTo("shop.example");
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
                "상세 설명",
                null
        ));
        entityManager.clear();

        ProductCatalog product = productCatalogRepository.findById(
                new ProductId("product-without-url")
        ).orElseThrow();

        assertThat(product.productUrl()).isNull();
    }

    private void saveCatalog(String id, String name, String brand, String category) {
        catalogJpaRepository.save(ProductCatalogJpaEntity.create(
                id,
                name,
                category,
                brand,
                null,
                0L,
                BigDecimal.ZERO,
                null,
                null
        ));
    }
}
