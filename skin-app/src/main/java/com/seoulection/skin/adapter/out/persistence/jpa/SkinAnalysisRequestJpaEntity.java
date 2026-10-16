package com.seoulection.skin.adapter.out.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "skin_analysis_request")
public class SkinAnalysisRequestJpaEntity {

    @Id
    private String requestId;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private String status;

    @Column(columnDefinition = "text")
    private String resultPayload;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant completedAt;

    /** 요청 시점에 만든 리포트(AILabTools 결과). 모델 결과는 이 리포트의 model_* 컬럼에 붙는다. V14 이전 행은 null. */
    private Long reportId;

    protected SkinAnalysisRequestJpaEntity() { }

    public SkinAnalysisRequestJpaEntity(String requestId, Long userId, Long reportId) {
        this.requestId = requestId;
        this.userId = userId;
        this.reportId = reportId;
        this.status = "PENDING";
        this.createdAt = Instant.now();
    }

    public void complete(String status, String resultPayload, Instant completedAt) {
        this.status = status;
        this.resultPayload = resultPayload;
        this.completedAt = completedAt;
    }

    public String getRequestId() { return requestId; }
    public Long getUserId() { return userId; }
    public String getStatus() { return status; }
    public String getResultPayload() { return resultPayload; }
    public Long getReportId() { return reportId; }
}
