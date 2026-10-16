package com.seoulection.skin.adapter.out.persistence.jpa;

import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.vo.CategoryScore;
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
                id, userId, rawId, skinType, skinTypeCode, categories, topConcerns, analyzedAt, photoSharpness);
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
