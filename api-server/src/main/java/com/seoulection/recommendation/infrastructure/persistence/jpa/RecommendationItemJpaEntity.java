package com.seoulection.recommendation.infrastructure.persistence.jpa;

import com.seoulection.recommendation.domain.entity.RecommendationItem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Entity
@Table(
        name = "recommendation_item",
        indexes = @Index(
                name = "idx_recommendation_item_user_cursor",
                columnList = "user_id, recommended_at, id"
        )
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecommendationItemJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "skin_report_id", nullable = false)
    private Long skinReportId;

    @Column(name = "algorithm_version", nullable = false)
    private String algorithmVersion;

    @Column(name = "recommended_at", nullable = false, updatable = false)
    private Instant recommendedAt;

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
        this.userId = item.userId();
        this.skinReportId = item.skinReportId();
        this.algorithmVersion = item.algorithmVersion();
        this.recommendedAt = item.recommendedAt();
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
                userId,
                skinReportId,
                algorithmVersion,
                recommendedAt,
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
