package com.seoulection.product.infrastructure.persistence.jpa;

import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.vo.ProductUrl;
import jakarta.persistence.Column;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "products_catalog")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductCatalogJpaEntity {

    @Id
    @Column(length = 64)
    private String id;

    @Column(nullable = false)
    private String name;

    private String category;

    private String brand;

    @Column(name = "thumbnail_url", length = 2048)
    private String thumbnailUrl;

    @Column(name = "mention_count")
    private Long mentionCount;

    @Column(name = "ad_ratio", precision = 8, scale = 5)
    private BigDecimal adRatio;

    /** 판매가(USD). 카탈로그 CSV에 값이 없는 상품은 null이다 — 가격 정렬은 이런 상품을 뒤로 민다. */
    @Column(precision = 10, scale = 2)
    private BigDecimal price;

    @Column(columnDefinition = "text")
    private String content;

    @OneToMany(mappedBy = "product", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    private List<ProductUrlJpaEntity> productUrls = new ArrayList<>();

    private ProductCatalogJpaEntity(
            String id,
            String name,
            String category,
            String brand,
            String thumbnailUrl,
            Long mentionCount,
            BigDecimal adRatio,
            BigDecimal price,
            String content
    ) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.brand = brand;
        this.thumbnailUrl = thumbnailUrl;
        this.mentionCount = mentionCount;
        this.adRatio = adRatio;
        this.price = price;
        this.content = content;
    }

    public static ProductCatalogJpaEntity create(
            String id,
            String name,
            String category,
            String brand,
            String thumbnailUrl,
            Long mentionCount,
            BigDecimal adRatio,
            BigDecimal price,
            String content
    ) {
        return new ProductCatalogJpaEntity(
                id, name, category, brand, thumbnailUrl,
                mentionCount, adRatio, price, content
        );
    }

    public ProductCatalogSummary toSummary() {
        return new ProductCatalogSummary(
                id,
                name,
                category,
                brand,
                thumbnailUrl,
                mentionCount,
                adRatio,
                price
        );
    }

    ProductCatalog toDetail() {
        return new ProductCatalog(
                id,
                name,
                brand,
                category,
                thumbnailUrl,
                mentionCount,
                adRatio,
                price,
                content,
                productUrls.stream()
                        .filter(ProductUrlJpaEntity::active)
                        .map(link -> new ProductUrl(link.url(), link.domain(), link.region()))
                        .toList()
        );
    }
}
