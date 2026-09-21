package com.seoulection.product.infrastructure.persistence.jpa;

import com.seoulection.product.application.dto.ProductReviewResult;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "product_reviews")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductReviewJpaEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "product_id", nullable = false, length = 64) private String productId;
    @Column(nullable = false, length = 50) private String category;
    @Column(name = "positive_raw", columnDefinition = "text") private String positiveRaw;
    @Column(name = "negative_raw", columnDefinition = "text") private String negativeRaw;
    @Column(name = "functional_cosmetic_status", length = 50) private String functionalCosmeticStatus;
    @Column(name = "positive_tag", length = 100) private String positiveTag;
    @Column(name = "positive_tag_count") private Integer positiveTagCount;
    @Column(name = "negative_tag", length = 100) private String negativeTag;
    @Column(name = "negative_tag_count") private Integer negativeTagCount;

    private static final String REGISTERED_FUNCTIONAL_STATUS_PREFIX = "등록됨";

    public ProductReviewResult toResult() {
        // 주름/멜라닌은 기능성화장품법상 심사·보고를 거쳐야 주름개선/미백 효과를 표방할 수 있다.
        // 등록되지 않은 상품은 긍정 태그를 노출하지 않아, 클라이언트가 카운트순 상위 태그를 뽑을 때도 제외된다.
        boolean isClaimCategory = "주름".equals(category) || "멜라닌".equals(category);
        boolean isRegistered = functionalCosmeticStatus != null
                && functionalCosmeticStatus.startsWith(REGISTERED_FUNCTIONAL_STATUS_PREFIX);
        boolean suppressPositiveTag = isClaimCategory && !isRegistered;
        return new ProductReviewResult(category, positiveRaw, negativeRaw, functionalCosmeticStatus,
                suppressPositiveTag ? null : positiveTag,
                suppressPositiveTag ? null : positiveTagCount,
                negativeTag, negativeTagCount);
    }
}
