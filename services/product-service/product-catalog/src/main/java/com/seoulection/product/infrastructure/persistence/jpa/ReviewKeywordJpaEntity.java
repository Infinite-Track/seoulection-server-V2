package com.seoulection.product.infrastructure.persistence.jpa;

import com.seoulection.product.application.dto.ReviewKeywordResult;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "reviews_keyword")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReviewKeywordJpaEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "product_id", nullable = false, length = 64)
    private String productId;
    @Column(nullable = false, length = 100)
    private String keyword;
    @Column(nullable = false)
    private double multiple;

    public ReviewKeywordResult toResult() {
        return new ReviewKeywordResult(keyword, multiple);
    }
}
