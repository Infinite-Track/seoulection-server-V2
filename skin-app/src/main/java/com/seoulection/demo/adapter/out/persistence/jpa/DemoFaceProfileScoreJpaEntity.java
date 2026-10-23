package com.seoulection.demo.adapter.out.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Objects;

/** {@code demo_face_profile_score}(V20) — (code, feature_key) 복합 키. */
@Entity
@Table(name = "demo_face_profile_score")
@IdClass(DemoFaceProfileScoreJpaEntity.Key.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DemoFaceProfileScoreJpaEntity {

    @Id
    @Column(length = 32)
    private String code;

    @Id
    @Column(name = "feature_key", length = 64)
    private String featureKey;

    @Column(nullable = false)
    private double score;

    String code() { return code; }
    String featureKey() { return featureKey; }
    double score() { return score; }

    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    public static class Key implements Serializable {
        private String code;
        private String featureKey;

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(code, k.code) && Objects.equals(featureKey, k.featureKey);
        }

        @Override
        public int hashCode() {
            return Objects.hash(code, featureKey);
        }
    }
}
