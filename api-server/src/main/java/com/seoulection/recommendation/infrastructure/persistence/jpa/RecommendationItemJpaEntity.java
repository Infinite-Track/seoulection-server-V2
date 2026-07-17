package com.seoulection.recommendation.infrastructure.persistence.jpa;

import com.seoulection.recommendation.domain.entity.RecommendationItem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(
        name = "recommendation_item",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_recommendation_item_batch_product",
                columnNames = {"batch_id", "product_id"}
        ),
        indexes = @Index(
                name = "idx_recommendation_item_batch_rank",
                columnList = "batch_id, rank"
        )
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecommendationItemJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_id", nullable = false)
    private UUID batchId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "batch_id",
            insertable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_recommendation_item_batch")
    )
    private RecommendationBatchJpaEntity batch;

    @Column(name = "product_id", nullable = false, length = 64)
    private String productId;

    @Column(nullable = false)
    private int rank;

    @Column(name = "brand_name")
    private String brandName;

    @Column(name = "category_name")
    private String categoryName;

    @Column(name = "final_score", precision = 8, scale = 3, nullable = false)
    private BigDecimal finalScore;

    @Column(name = "risk_score", precision = 8, scale = 3, nullable = false)
    private BigDecimal riskScore;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "matched_features", columnDefinition = "jsonb", nullable = false)
    private List<String> matchedFeatures;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "score_detail", columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> scoreDetail;

    private RecommendationItemJpaEntity(RecommendationItem item) {
        this.id = item.id();
        this.batchId = item.batchId();
        this.productId = item.productId();
        this.rank = item.rank();
        this.brandName = item.brandName();
        this.categoryName = item.categoryName();
        this.finalScore = item.finalScore();
        this.riskScore = item.riskScore();
        this.matchedFeatures = item.matchedFeatures();
        this.scoreDetail = item.scoreDetail();
    }

    static RecommendationItemJpaEntity fromDomain(RecommendationItem item) {
        return new RecommendationItemJpaEntity(item);
    }

    RecommendationItem toDomain() {
        return new RecommendationItem(
                id,
                batchId,
                productId,
                rank,
                brandName,
                categoryName,
                finalScore,
                riskScore,
                matchedFeatures,
                scoreDetail
        );
    }
}
