package com.seoulection.skin.adapter.out.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/** {@code skin_analyzer_feature} — (analyzer, feature_key) 복합 키. 스키마는 V18, 어드민에 같은 매핑이 있다. */
@Entity
@Table(name = "skin_analyzer_feature")
@IdClass(SkinAnalyzerFeatureJpaEntity.Key.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SkinAnalyzerFeatureJpaEntity {

    @Id
    @Column(nullable = false, length = 32)
    private String analyzer;

    @Id
    @Column(name = "feature_key", nullable = false, length = 64)
    private String featureKey;

    String featureKey() {
        return featureKey;
    }

    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    public static class Key implements Serializable {
        private String analyzer;
        private String featureKey;

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && analyzer.equals(k.analyzer) && featureKey.equals(k.featureKey);
        }

        @Override
        public int hashCode() {
            return analyzer.hashCode() * 31 + featureKey.hashCode();
        }
    }
}
