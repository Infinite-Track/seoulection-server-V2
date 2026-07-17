package com.seoulection.product.infrastructure.persistence.jpa;

import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.vo.ProductUrl;
import jakarta.persistence.Column;
import jakarta.persistence.ConstraintMode;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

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

    @Column(columnDefinition = "text")
    private String content;

    @Column(name = "products_url_id")
    private Long productsUrlId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "products_url_id",
            referencedColumnName = "id",
            insertable = false,
            updatable = false,
            foreignKey = @ForeignKey(value = ConstraintMode.NO_CONSTRAINT)
    )
    private ProductUrlJpaEntity productUrl;

    private ProductCatalogJpaEntity(
            String id,
            String name,
            String category,
            String brand,
            String thumbnailUrl,
            Long mentionCount,
            BigDecimal adRatio,
            String content,
            Long productsUrlId
    ) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.brand = brand;
        this.thumbnailUrl = thumbnailUrl;
        this.mentionCount = mentionCount;
        this.adRatio = adRatio;
        this.content = content;
        this.productsUrlId = productsUrlId;
    }

    public static ProductCatalogJpaEntity create(
            String id,
            String name,
            String category,
            String brand,
            String thumbnailUrl,
            Long mentionCount,
            BigDecimal adRatio,
            String content,
            Long productsUrlId
    ) {
        return new ProductCatalogJpaEntity(
                id, name, category, brand, thumbnailUrl,
                mentionCount, adRatio, content, productsUrlId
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
                adRatio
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
                content,
                productUrl == null
                        ? null
                        : new ProductUrl(productUrl.url(), productUrl.domain())
        );
    }
}
