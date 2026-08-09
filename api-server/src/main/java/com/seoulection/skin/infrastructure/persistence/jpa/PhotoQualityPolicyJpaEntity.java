package com.seoulection.skin.infrastructure.persistence.jpa;

import com.seoulection.skin.domain.entity.PhotoQualityPolicy;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 사진 품질 정책(Postgres)의 <b>영속성 엔티티</b>. 서비스 전체에 딱 1행({@code id=1}, 자연 키)만 존재한다.
 *
 * <p>⚠️ {@code SurveyOption}과 같은 이유로 <b>이 테이블은 어드민도 함께 쓸 수 있다</b> — 컬럼을 바꿀 땐
 * 어드민 쪽 대응 엔티티도 같이 고려할 것.
 */
@Entity
@Table(name = "photo_quality_policy")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PhotoQualityPolicyJpaEntity {

    /** 항상 1 — 서비스 전체 설정이라 여러 행을 둘 이유가 없다. */
    @Id
    private Long id;

    @Column(name = "default_photo_weight", nullable = false)
    private double defaultPhotoWeight;

    PhotoQualityPolicy toDomain() {
        return new PhotoQualityPolicy(defaultPhotoWeight);
    }
}
