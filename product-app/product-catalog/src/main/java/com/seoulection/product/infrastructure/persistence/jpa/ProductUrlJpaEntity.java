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

    /**
     * 노출 순서(1..3). 숨긴 링크는 null 이다.
     * ⚠️ 쓰는 쪽은 둘이다 — product-admin 의 내부 API 와, product-db 에 소비자로 붙는 admin-server(JDBC).
     *    둘 다 "활성 링크는 최대 3개, 순서는 1부터 빈틈 없이"를 지킨다.
     */
    @Column(name = "display_order")
    private Integer displayOrder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private ProductCatalogJpaEntity product;

    private ProductUrlJpaEntity(String url, String domain, String region, Integer displayOrder,
                                ProductCatalogJpaEntity product) {
        this.url = url;
        this.domain = domain;
        this.region = region;
        this.active = true;
        this.displayOrder = displayOrder;
        this.product = product;
    }

    public static ProductUrlJpaEntity create(String url, String domain, String region, ProductCatalogJpaEntity product) {
        return create(url, domain, region, 1, product);
    }

    public static ProductUrlJpaEntity create(String url, String domain, String region, Integer displayOrder,
                                             ProductCatalogJpaEntity product) {
        return new ProductUrlJpaEntity(url, domain, region, displayOrder, product);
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

    Integer displayOrder() {
        return displayOrder;
    }
}
