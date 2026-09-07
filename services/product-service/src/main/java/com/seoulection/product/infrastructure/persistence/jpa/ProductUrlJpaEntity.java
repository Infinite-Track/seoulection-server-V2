package com.seoulection.product.infrastructure.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "products_url")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductUrlJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, columnDefinition = "text")
    private String url;

    @Column(length = 255)
    private String domain;

    @Column(nullable = false, length = 8)
    private String region;

    @Column(nullable = false)
    private boolean active;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private ProductCatalogJpaEntity product;

    private ProductUrlJpaEntity(String url, String domain, String region, ProductCatalogJpaEntity product) {
        this.url = url;
        this.domain = domain;
        this.region = region;
        this.active = true;
        this.product = product;
    }

    public static ProductUrlJpaEntity create(String url, String domain, String region, ProductCatalogJpaEntity product) {
        return new ProductUrlJpaEntity(url, domain, region, product);
    }

    public Long id() {
        return id;
    }

    String url() {
        return url;
    }

    String domain() {
        return domain;
    }

    String region() {
        return region;
    }

    boolean active() {
        return active;
    }
}
