package com.seoulection.skin.adapter.out.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;

/**
 * 비동기 분석 요청 한 건. 요청 시점에는 리포트가 없고(모델 워커의 완료 이벤트가 만든다), 그때까지 리포트에 들어갈
 * 입력(선명도)을 이 행이 들고 있는다.
 */
@Entity
@Table(name = "skin_analysis_request")
public class SkinAnalysisRequestJpaEntity {

    public static final String PENDING = "PENDING";
    public static final String SUCCEEDED = "SUCCEEDED";
    public static final String FAILED = "FAILED";

    @Id
    private String requestId;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private String status;

    /** 완료 때 SSE 로 보낸(그리고 재접속 때 다시 보낼) 본문. 대기 중이면 null. */
    @Column(columnDefinition = "text")
    private String resultPayload;

    /** 모델 워커의 실패 코드(NO_FACE·LOW_QUALITY·MODEL_ERROR). 성공·대기 중이면 null. */
    private String failureReason;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant completedAt;

    /** 완료 이벤트로 만든 리포트. 대기 중·실패면 null. */
    private Long reportId;

    /** 프론트가 촬영 시점에 보낸 정면 사진 선명도(0.0~1.0). 안 보냈으면 null. 리포트가 만들어질 때 옮겨 간다. */
    private Double photoSharpness;

    /** 요청에 들어간 사진 방향. 완료 때 모델 원문(Mongo)의 poses 로 옮겨 적는다. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<String> poses;

    protected SkinAnalysisRequestJpaEntity() { }

    public SkinAnalysisRequestJpaEntity(String requestId, Long userId, Double photoSharpness, List<String> poses) {
        this.requestId = requestId;
        this.userId = userId;
        this.photoSharpness = photoSharpness;
        this.poses = poses;
        this.status = PENDING;
        this.createdAt = Instant.now();
    }

    public boolean isPending() {
        return PENDING.equals(status);
    }

    /** 성공 — 리포트가 만들어진 뒤 그 id 와 함께. */
    public void succeed(Long reportId, String resultPayload, Instant completedAt) {
        this.status = SUCCEEDED;
        this.reportId = reportId;
        this.failureReason = null;
        this.resultPayload = resultPayload;
        this.completedAt = completedAt;
    }

    public void fail(String failureReason, String resultPayload, Instant completedAt) {
        this.status = FAILED;
        this.failureReason = failureReason;
        this.resultPayload = resultPayload;
        this.completedAt = completedAt;
    }

    public String getRequestId() { return requestId; }
    public Long getUserId() { return userId; }
    public String getStatus() { return status; }
    public String getResultPayload() { return resultPayload; }
    public String getFailureReason() { return failureReason; }
    public Long getReportId() { return reportId; }
    public Double getPhotoSharpness() { return photoSharpness; }
    public List<String> getPoses() { return poses; }
    public Instant getCompletedAt() { return completedAt; }
}
