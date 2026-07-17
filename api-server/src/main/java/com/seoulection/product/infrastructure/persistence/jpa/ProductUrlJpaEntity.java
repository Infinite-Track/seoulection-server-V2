package com.seoulection.product.infrastructure.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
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

    private ProductUrlJpaEntity(String url, String domain) {
        this.url = url;
        this.domain = domain;
    }

    public static ProductUrlJpaEntity create(String url, String domain) {
        return new ProductUrlJpaEntity(url, domain);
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
}
