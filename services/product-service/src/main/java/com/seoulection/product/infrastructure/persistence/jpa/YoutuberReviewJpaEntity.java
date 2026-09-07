package com.seoulection.product.infrastructure.persistence.jpa;

import com.seoulection.product.application.dto.YoutuberReviewResult;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;

@Entity
@Table(name = "youtuber_reviews")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class YoutuberReviewJpaEntity {
    @Id private Long id;
    @Column(name = "product_id", nullable = false) private String productId;
    @Column(name = "youtuber_name") private String youtuberName;
    @Column(name = "video_url") private String videoUrl;
    @Column(name = "ad_likelihood") private BigDecimal adLikelihood;
    @Column(columnDefinition = "text") private String review;

    public YoutuberReviewResult toResult() {
        return new YoutuberReviewResult(youtuberName, videoUrl, adLikelihood, review);
    }
}
