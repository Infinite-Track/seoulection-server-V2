package com.seoulection.feedback.adapter.out.persistence.jpa;

import com.seoulection.feedback.domain.entity.Feedback;
import com.seoulection.feedback.domain.entity.FeedbackSource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** 피드백(Postgres {@code feedback})의 영속성 엔티티. 도메인 {@link Feedback} 과 분리한다. */
@Entity
@Table(name = "feedback")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FeedbackJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "skin_report_id")
    private Long skinReportId;

    @Column(name = "guest_analysis_id", length = 64)
    private String guestAnalysisId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private FeedbackSource source;

    @Column(nullable = false, length = 1000)
    private String message;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    static FeedbackJpaEntity from(Feedback feedback) {
        FeedbackJpaEntity entity = new FeedbackJpaEntity();
        entity.userId = feedback.userId();
        entity.skinReportId = feedback.skinReportId();
        entity.guestAnalysisId = feedback.guestAnalysisId();
        entity.source = feedback.source();
        entity.message = feedback.message();
        entity.createdAt = feedback.createdAt();
        return entity;
    }

    Long id() {
        return id;
    }
}
