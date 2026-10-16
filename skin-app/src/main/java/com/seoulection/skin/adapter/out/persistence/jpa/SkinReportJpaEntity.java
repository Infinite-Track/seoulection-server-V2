package com.seoulection.skin.adapter.out.persistence.jpa;

import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.skin.domain.vo.ModelAnalysisResult;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 가공 리포트(Postgres)의 <b>영속성 엔티티</b>. 순수 도메인 {@link SkinReport}과 분리해
 * JPA/jsonb 매핑 관심사를 이 클래스에 가둔다(도메인은 영속 기술을 모른다).
 *
 * <p>{@code categories}/{@code topConcerns}는 jsonb 한 컬럼에 통째 저장한다. 11지표는
 * 안정적 계약이지만 SQL 필터가 필요해지기 전까진 컬럼으로 펼치지 않는다(필요해지면 그때 승격).
 * Hibernate가 클래스패스의 Jackson 3로 직렬화한다({@code @JdbcTypeCode(JSON)}).
 */
@Entity
@Table(name = "skin_report")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SkinReportJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;            // 로그인 사용자(users.id). 로그인 필수라 not null.

    @Column
    private String rawId;           // Mongo skin_analysis_raw _id. 원본 없는 Mock 경로는 null.

    @Column(nullable = false)
    private String skinType;        // 한글 표기(예: "중성")

    @Column(nullable = false)
    private String skinTypeCode;    // 머신 코드(예: "normal") — 추천 도메인 매칭용 안정 키

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private List<CategoryScore> categories;     // 11지표 스냅샷(무손실)

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private List<String> topConcerns;           // 점수 낮은 순 Top3 카테고리 key

    @Column(nullable = false)
    private Instant analyzedAt;

    /** null 허용 — 프론트가 선명도를 안 보낸 분석은 추천 계산이 어드민 기본값으로 대신한다. */
    @Column
    private Double photoSharpness;

    @Column(nullable = false)
    private int expiredReminderSequence;

    private Instant expiredLastSentAt;

    // ── 자체 모델 워커 결과(V14). 비동기 경로의 완료 이벤트가 채운다. 동기 경로·미완료면 전부 null.
    //    11지표(categories)와 구조가 달라 섞지 않고 원형대로 둔다 — ModelAnalysisResult 참조.
    private Double modelTotalScore;
    private Double modelSkinAge;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Double> modelRegionScores;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> modelMetrics;
    private String modelVersion;
    private Instant modelCompletedAt;

    private SkinReportJpaEntity(Long id, Long userId, String rawId, String skinType, String skinTypeCode,
                                List<CategoryScore> categories, List<String> topConcerns, Instant analyzedAt,
                                Double photoSharpness) {
        this.id = id;
        this.userId = userId;
        this.rawId = rawId;
        this.skinType = skinType;
        this.skinTypeCode = skinTypeCode;
        this.categories = categories;
        this.topConcerns = topConcerns;
        this.analyzedAt = analyzedAt;
        this.photoSharpness = photoSharpness;
        this.expiredReminderSequence = 0;
    }

    static SkinReportJpaEntity fromDomain(SkinReport r) {
        return new SkinReportJpaEntity(r.id(), r.userId(), r.rawId(), r.skinType(), r.skinTypeCode(),
                r.categories(), r.topConcerns(), r.analyzedAt(), r.photoSharpness());
    }

    SkinReport toDomain() {
        return new SkinReport(
                id, userId, rawId, skinType, skinTypeCode, categories, topConcerns, analyzedAt, photoSharpness,
                modelResult());
    }

    private ModelAnalysisResult modelResult() {
        if (modelCompletedAt == null) return null;
        return new ModelAnalysisResult(modelTotalScore, modelRegionScores, modelMetrics, modelSkinAge,
                modelVersion, modelCompletedAt);
    }

    /**
     * 모델 워커 결과를 붙인다. 같은 이벤트가 두 번 와도(최소 1회 전달) 같은 값을 다시 쓸 뿐이라 멱등이다.
     * ⚠️ {@link #fromDomain} 으로 새 엔티티를 만들어 save 하지 말 것 — 만료 알림 컬럼이 0 으로 덮인다. 영속 엔티티를 고친다.
     */
    public void attachModelResult(ModelAnalysisResult result) {
        this.modelTotalScore = result.totalScore();
        this.modelSkinAge = result.skinAge();
        this.modelRegionScores = result.regionScores();
        this.modelMetrics = result.metrics();
        this.modelVersion = result.modelVersion();
        this.modelCompletedAt = result.completedAt();
    }

    public void markExpiredReminderSent(Instant sentAt) {
        this.expiredReminderSequence++;
        this.expiredLastSentAt = sentAt;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Instant getAnalyzedAt() { return analyzedAt; }
    public int getExpiredReminderSequence() { return expiredReminderSequence; }
}
